#!/usr/bin/env python3
"""proot'u Termux'un resmi paket deposundan alır, SHA256 doğrular, jniLibs'e koyar."""
import hashlib, io, os, subprocess, tempfile, urllib.request

BASE = "https://packages.termux.dev/apt/termux-main/"
ARCH = {"arm64-v8a": "aarch64", "x86_64": "x86_64"}

def get(url):
    with urllib.request.urlopen(url, timeout=120) as r:
        return r.read()

for abi, arch in ARCH.items():
    index = get(f"{BASE}dists/stable/main/binary-{arch}/Packages").decode()
    packages = {}
    for block in index.split("\n\n"):
        f = dict(l.split(": ", 1) for l in block.splitlines() if ": " in l and not l.startswith(" "))
        if "Package" in f:
            packages[f["Package"]] = f
    wanted, queue = set(), ["proot"]
    while queue:
        name = queue.pop()
        if name in wanted:
            continue
        wanted.add(name)
        queue += [d.split()[0] for d in packages[name].get("Depends", "").split(",") if d.strip()]
    out = f"app/src/main/jniLibs/{abi}"
    os.makedirs(out, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        for name in sorted(wanted):
            data = get(BASE + packages[name]["Filename"])
            assert hashlib.sha256(data).hexdigest() == packages[name]["SHA256"], name
            deb = os.path.join(tmp, name + ".deb")
            open(deb, "wb").write(data)
            subprocess.run(["dpkg-deb", "-x", deb, os.path.join(tmp, "root")], check=True)
            print(abi, name, packages[name]["Version"])
        usr = os.path.join(tmp, "root/data/data/com.termux/files/usr")
        copy = {"bin/proot": "libproot.so", "libexec/proot/loader": "libproot-loader.so"}
        for lib in os.listdir(os.path.join(usr, "lib")):
            path = os.path.join("lib", lib)
            if lib.startswith("libtalloc.so"):
                copy[path] = "libtalloc.so"
            elif lib.endswith(".so"):
                copy[path] = lib
        for src, name in copy.items():
            real = os.path.realpath(os.path.join(usr, src))
            open(os.path.join(out, name), "wb").write(open(real, "rb").read())

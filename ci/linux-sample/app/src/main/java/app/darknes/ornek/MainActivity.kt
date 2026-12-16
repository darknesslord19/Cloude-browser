package app.darknes.ornek

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

data class Message(val text: String)

class MainActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val message = Message("Kotlin + Gradle telefonda derlendi")
        setContentView(TextView(this).apply { text = message.text; textSize = 22f; gravity = Gravity.CENTER })
    }
}

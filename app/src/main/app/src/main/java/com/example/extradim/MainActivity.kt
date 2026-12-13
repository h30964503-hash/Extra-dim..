package com.example.extradim

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this)
        tv.text = "Hello, Extra Dim works"
        tv.textSize = 24f
        tv.setPadding(64, 200, 64, 64)
        setContentView(tv)
    }
}

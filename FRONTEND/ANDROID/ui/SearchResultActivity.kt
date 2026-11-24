package com.alone.ui

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import com.alone.R

/**
 * Activity used by the `search_information` tool to present the fetched information.
 * It shows the query at the top and the raw JSON (or formatted text) in a scrollable view.
 * The background uses the existing `WaterBallWaveView` to give the "liquid wave" visual style.
 */
class SearchResultActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search_result)

        // Retrieve the data passed by the tool.
        val query = intent.getStringExtra("query") ?: ""
        val result = intent.getStringExtra("result") ?: ""

        // Populate UI elements.
        findViewById<TextView>(R.id.tvQuery).text = "Results for \"$query\""
        findViewById<TextView>(R.id.tvResult).text = result
    }
}

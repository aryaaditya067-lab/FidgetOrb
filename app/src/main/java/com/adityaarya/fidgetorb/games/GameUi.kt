package com.adityaarya.fidgetorb.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.Palette

/** Centered end-of-game card shared by all games. */
@Composable
fun BoxScope.ResultCard(title: String, line: String, hint: String = "tap to play again") {
    Column(
        Modifier
            .align(Alignment.Center)
            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(title, style = TextStyle(color = Palette.Core, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
        if (line.isNotEmpty()) {
            BasicText(line, style = TextStyle(color = Palette.Soft, fontSize = 11.sp, textAlign = TextAlign.Center))
        }
        BasicText(hint, style = TextStyle(color = Palette.Soft.copy(alpha = 0.7f), fontSize = 10.sp, textAlign = TextAlign.Center))
    }
}

package com.itskxi.money.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.WordPlace
import com.itskxi.money.domain.wordList
import com.itskxi.money.ui.me.PrimaryButton
import com.itskxi.money.ui.theme.MoneyTheme

/** Sheet with the words of a notification, to tap a name or a card in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WordPickerSheet(title: String, sample: RuleSampleUi, onPick: (WordPlace) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MoneyTheme.colors.bgSurface,
    ) { WordPickerContent(title, sample, onPick) }
}

/** The chosen words: from [first] to [last] of the title or of the text. */
data class WordRange(val inTitle: Boolean, val first: Int, val last: Int) {
    operator fun contains(word: Int) = word in first..last
}

/** The first tap chooses a word, a second one everything between the two; after that it starts over. */
internal fun WordRange?.tapped(inTitle: Boolean, word: Int): WordRange =
    if (this == null || this.inTitle != inTitle || first != last || word == first) WordRange(inTitle, word, word) else WordRange(inTitle, minOf(first, word), maxOf(last, word))

@Composable
fun WordPickerContent(title: String, sample: RuleSampleUi, onPick: (WordPlace) -> Unit, modifier: Modifier = Modifier, start: WordRange? = null) {
    val colors = MoneyTheme.colors
    var range by remember { mutableStateOf(start) }
    val place = range?.let { WordPlace.of(sample.title, sample.text, it.inTitle, it.first, it.last) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.inkPrimary)
        Text(stringResource(R.string.rules_place_hint), fontSize = 13.5.sp, lineHeight = 18.sp, color = colors.inkSecondary)
        listOf(true, false).forEach { inTitle ->
            val words = (if (inTitle) sample.title else sample.text).wordList()
            if (words.isNotEmpty()) Words(words, range?.takeIf { it.inTitle == inTitle }) { range = range.tapped(inTitle, it) }
        }
        // Words that could not be found again would name nobody next time.
        if (range != null && place == null) Text(stringResource(R.string.rules_place_wrong), fontSize = 12.5.sp, lineHeight = 17.sp, color = colors.danger)
        PrimaryButton(stringResource(R.string.rules_place_use), place != null) { place?.let(onPick) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Words(words: List<String>, range: WordRange?, onTap: (Int) -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        words.forEachIndexed { index, word ->
            val on = range != null && index in range
            Text(
                word,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (on) colors.onAccent else colors.inkPrimary,
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) colors.accent else colors.bgSubtle)
                    .semantics { selected = on }
                    .clickable(role = Role.Button) { onTap(index) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            )
        }
    }
}

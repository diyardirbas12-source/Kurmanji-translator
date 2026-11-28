package com.omega.kurmanjitranslator

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { TranslatorScreen() } }
    }
}

@Composable
fun TranslatorScreen(vm: TranslatorViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { vm.setFile(it) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("KURMANJI TRANSLATOR Ω", style = MaterialTheme.typography.headlineSmall)
        Text("ترجمة الصوت الكرمانجي إلى العربية والإنجليزية")
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. اختر فيديو أو ملفاً صوتياً")
                Button(onClick = { picker.launch(arrayOf("video/*", "audio/*")) }) { Text("اختيار ملف") }
                Text(state.fileName.ifBlank { "لم يتم اختيار ملف بعد" })
            }
        }
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2. لغات الترجمة")
                Text("اللغة المصدر: الكرمانجية")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = state.arabic, onClick = { vm.toggleArabic() }, label = { Text("العربية") })
                    FilterChip(selected = state.english, onClick = { vm.toggleEnglish() }, label = { Text("English") })
                }
                Button(
                    enabled = state.uri != null && (state.arabic || state.english) && !state.busy,
                    onClick = { vm.translate() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (state.busy) "جارٍ التحليل والترجمة..." else "بدء الترجمة") }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
        state.transcript?.let {
            Text("النص المستخرج", style = MaterialTheme.typography.titleMedium)
            Text(it)
        }
        state.arabicSrt?.let { ExportCard("الترجمة العربية SRT", it) }
        state.englishSrt?.let { ExportCard("English subtitles SRT", it) }
        Text("يتطلب هذا الإصدار خادماً لمعالجة الصوت ونماذج الذكاء الاصطناعي.")
    }
}

@Composable
private fun ExportCard(title: String, content: String) {
    var expanded by remember { mutableStateOf(false) }
    Card {
        Column(Modifier.padding(12.dp)) {
            Text(title)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "إخفاء" else "معاينة") }
            if (expanded) Text(content)
        }
    }
}

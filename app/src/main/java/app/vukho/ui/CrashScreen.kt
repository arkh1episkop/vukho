package app.vukho.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vukho.ui.theme.Ios
import app.vukho.ui.theme.Type

@Composable
fun CrashScreen(text: String, onContinue: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Ios.bg)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        TextBlock("Последняя ошибка", Type.largeTitle.copy(fontSize = 28.sp))
        TextBlock(
            "Приложение упало в прошлый запуск. Скопируйте текст, если нужно отправить его для разбора.",
            Type.footer,
            Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .background(Ios.card)
                .padding(12.dp),
        ) {
            androidx.compose.material3.Text(
                text = text,
                color = Ios.label,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
        TextBlock(
            "Копировать",
            Type.body.copy(color = Ios.blue),
            Modifier
                .padding(top = 16.dp)
                .clickable {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("vukho-crash", text))
                    Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                },
        )
        TextBlock(
            "Продолжить",
            Type.body.copy(color = Ios.blue),
            Modifier
                .padding(top = 12.dp, bottom = 8.dp)
                .clickable(onClick = onContinue),
        )
    }
}

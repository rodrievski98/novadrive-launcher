package com.novadrive.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novadrive.launcher.data.SoundCfg
import com.novadrive.launcher.data.Store
import com.novadrive.launcher.service.NovaSound

private val Purple = Color(0xFFB79CFF)

@Composable
fun SoundScreen(onBack: () -> Unit) {
    val c = Store.sound.value
    fun set(n: SoundCfg) { Store.setSound(n); NovaSound.apply() }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("NovaSound", onBack) {
            Switch(
                checked = c.on, onCheckedChange = { set(c.copy(on = it)) },
                colors = SwitchDefaults.colors(checkedTrackColor = Purple, checkedThumbColor = C.Text),
            )
        }
        if (!NovaSound.active()) {
            InfoCard("Esperando música", "NovaSound se activa en cuanto Spotify u otra app empieza a sonar.") {}
        }

        Column(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("PERFIL")
            val names = SoundCfg.presets.keys.toList() + "Personal"
            names.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { n ->
                        val sel = c.preset == n
                        Box(
                            Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (sel) Purple else C.Card2)
                                .clickable { SoundCfg.presets[n]?.let { p -> set(p.copy(on = c.on, loud = c.loud)) } ?: set(c.copy(preset = n)) },
                            contentAlignment = Alignment.Center,
                        ) { Text(n, color = if (sel) C.Bg else C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Knob("Sonido envolvente", "Abre el sonido para que se sienta alrededor de ti", "${c.virt / 10}%", c.virt / 1000f, Purple) {
                set(c.copy(virt = (it * 1000).toInt(), preset = "Personal"))
            }
            Knob("Graves", "Refuerza los bajos", "${c.bass / 10}%", c.bass / 1000f, Purple) {
                set(c.copy(bass = (it * 1000).toInt(), preset = "Personal"))
            }
            Knob("Volumen extra", "Sube por encima del máximo de la radio. Si se oye distorsionado, bájalo.",
                "+${c.loud / 100} dB", c.loud / 1000f, C.Orange) {
                set(c.copy(loud = ((it * 10).toInt() * 100)))
            }
        }

        Column(Modifier.fillMaxWidth().clip(R24).background(C.Card).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label("ECUALIZADOR")
            NovaSound.bandLabels.forEachIndexed { i, label ->
                val lvl = c.eq.getOrElse(i) { 0 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = C.Text2, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp).fillMaxWidth(0.16f))
                    Slider(
                        value = (lvl + 1200) / 2400f,
                        onValueChange = { v ->
                            val nl = c.eq.toMutableList().also { it[i] = ((v * 2400 - 1200) / 50).toInt() * 50 }
                            set(c.copy(eq = nl, preset = "Personal"))
                        },
                        colors = SliderDefaults.colors(thumbColor = C.Text, activeTrackColor = Purple, inactiveTrackColor = C.Line),
                        modifier = Modifier.weight(1f),
                    )
                    Text("${if (lvl > 0) "+" else ""}${lvl / 100} dB", color = C.Muted, fontSize = 13.sp,
                        modifier = Modifier.padding(start = 8.dp).fillMaxWidth(0.5f))
                }
            }
        }
        Text("Tip: la opción Car Amplifier de tu radio también ajusta el sonido; úsalas juntas.", color = C.Dim, fontSize = 13.sp)
    }
}

@Composable
private fun Knob(title: String, hint: String, value: String, frac: Float, color: Color, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(hint, color = C.Muted, fontSize = 13.sp)
        Slider(
            value = frac.coerceIn(0f, 1f), onValueChange = onChange,
            colors = SliderDefaults.colors(thumbColor = C.Text, activeTrackColor = color, inactiveTrackColor = C.Line),
        )
    }
}

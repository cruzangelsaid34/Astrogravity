package id.vern.antigravity.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.vern.antigravity.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Reflexion Michi del dia, igual que en la pagina web de MichiHub.
 *
 * Una reflexion por dia, tomada de la misma lista de la web. Las
 * flechas permiten ver las reflexiones de otros dias. No necesita
 * internet ni cuenta.
 */
private val REFLEXIONES_MICHI = listOf(
        "Un gato no se disculpa por descansar. Descansar también es trabajo.",
        "Si algo te queda grande hoy, siéntate en la caja que sí te queda.",
        "No todo lo que se cae de la mesa necesitaba ser empujado, pero a veces ayuda a soltar.",
        "Estirarte despacio antes de empezar el día también cuenta como empezar.",
        "Puedes ignorar lo que no te suma sin dar explicaciones.",
        "La curiosidad sin prisa llega a lugares donde la prisa no entra.",
        "Busca el rayo de sol de tu día y quédate ahí un rato.",
        "Ronronear es decirle al mundo que estás bien, aunque sea en voz baja.",
        "Cuando no entiendas algo, obsérvalo en silencio. Casi siempre se explica solo.",
        "No tienes que estar disponible para todos a todas horas.",
        "Cazar mariposas imaginarias también es una forma de entrenar la atención.",
        "Aterrizar de pie no es suerte: es practicar caer muchas veces.",
        "Hoy elige una sola cosa y hazla con toda tu atención.",
        "Pedir cariño cuando lo necesitas no es debilidad.",
        "El mejor momento para dormir una siesta suele ser el que ya sientes.",
        "Los límites claros, dichos con calma, se respetan mejor que los gritos.",
        "Lo suave no es lo contrario de lo fuerte.",
        "Si la puerta está cerrada, espera. O maúlla. Pero no te rasques por dentro.",
        "A veces la mejor respuesta es mirar por la ventana y respirar.",
        "Cada día es una oportunidad de explorar un rincón que ya conoces con ojos nuevos.",
        "Cuidar tu espacio es cuidarte a ti.",
        "No compares tu ritmo con el de otro: cada gato tiene su hora de correr.",
        "Tu paz vale más que tener la razón.",
        "Lo que empieza con un pequeño salto puede terminar en la estantería más alta.",
        "Descansa antes de estar agotado, no después.",
        "Se puede ser independiente y aun así buscar compañía.",
        "Un buen lugar se reconoce porque ahí te dan ganas de estirarte.",
        "Perder el rumbo un rato es parte de explorar.",
        "Vuelve a lo básico: comer, beber, moverte, dormir, jugar.",
        "No lo tomes personal: a veces el gato solo tenía otros planes.",
        "Tu atención es un regalo, no la repartas a quien no la cuida.",
        "Jugar no es perder el tiempo. Es la forma más antigua de aprender.",
        "Si algo te da miedo, míralo de lejos, acércate poco a poco y decide después.",
        "No hay prisa por ser útil todo el tiempo.",
        "Pequeñas rutinas hacen grandes días.",
        "Descubrir tu lugar favorito de la casa ya es un logro.",
        "Sé amable con quien está aprendiendo a acercarse.",
        "Hoy puedes cambiar de opinión sin dar explicaciones largas.",
        "Un buen amigo se queda contigo en silencio y no se va.",
        "La calma no es ausencia de ruido, es saber dónde acurrucarte.",
        "Aprende a distinguir entre lo urgente y lo que solo hace ruido.",
        "Algunas noches lo mejor es apagar todo y escuchar la lluvia.",
        "Si te equivocaste, límpiate las patas y sigue caminando con dignidad.",
        "No necesitas justificar tus ganas de descansar.",
        "Observa más, reacciona menos.",
        "Todo lo que se disfruta con calma dura más.",
        "Hay días de ir por la lámpara y días de quedarse en la manta. Ambos valen.",
        "El mundo se ve distinto desde arriba del armario. Cambia de perspectiva.",
        "Volver a casa también es una forma de avanzar.",
        "Escucha a tu cuerpo: sabe cuándo es hora de moverse y cuándo de quedarse quieto.",
        "No todas las batallas merecen tus uñas.",
        "Un poco de leche tibia y música baja arreglan más de lo que parece.",
        "Lo que hoy no salió puede esperar a mañana sin culpa.",
        "Elige con quién compartes tu sofá.",
        "Ser cuidadoso no es ser miedoso: es saber dónde pisas.",
        "Agradece las cosas pequeñas: una manta, un rincón tibio, un plato lleno.",
        "Deja que las cosas buenas te encuentren; a veces ya vienen en camino.",
        "Da vueltas las veces que necesites antes de acostarte. Nadie te apura.",
        "Tu forma de ser es suficiente, incluso cuando nadie te aplaude.",
        "Cuando dudes, haz una pausa, estírate y vuelve a mirar.",
        "Confía en tu instinto, pero verifica que la caja tenga fondo.",
        "Que el día termine con algo que te haga ronronear."
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReflexionScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var desplazamiento by remember { mutableIntStateOf(0) }
    val hoy = LocalDate.now()
    val fecha = hoy.plusDays(desplazamiento.toLong())
    val indice = ((fecha.toEpochDay() % REFLEXIONES_MICHI.size) + REFLEXIONES_MICHI.size) % REFLEXIONES_MICHI.size
    val texto = REFLEXIONES_MICHI[indice.toInt()]
    val fechaTexto = fecha.format(
        DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", Locale("es", "MX"))
    ).replaceFirstChar { it.uppercase() }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.nav_item_reflexion), fontWeight = FontWeight.Bold) })
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_michihub_paw),
                contentDescription = "MichiHub",
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = fechaTexto,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { desplazamiento-- }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Día anterior"
                    )
                }
                Text(
                    text = if (desplazamiento == 0) "Reflexión Michi del día" else "Otra reflexión",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { desplazamiento++ }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Día siguiente"
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = texto,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Row {
                Button(onClick = { compartirReflexion(context, texto) }) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Compartir")
                }
                Spacer(modifier = Modifier.width(12.dp))
                Button(onClick = { copiarReflexion(context, texto) }) {
                    Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copiar")
                }
            }
        }
    }
}

private fun compartirReflexion(context: Context, texto: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Reflexión Michi del día: $texto")
    }
    context.startActivity(Intent.createChooser(intent, "Compartir reflexión"))
}

private fun copiarReflexion(context: Context, texto: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Reflexión Michi", texto))
    Toast.makeText(context, "Reflexión copiada", Toast.LENGTH_SHORT).show()
}

package id.vern.antigravity.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.vern.antigravity.R
import kotlinx.coroutines.delay

/**
 * Juegos de MichiHub: Tres en Raya y Memoria.
 *
 * Son los mismos juegos de la pagina web de MichiHub, jugables sin
 * internet y sin cuenta. No tocan el chat ni las publicaciones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesScreen(modifier: Modifier = Modifier) {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.nav_item_juegos), fontWeight = FontWeight.Bold) })
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { tab = 0 },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Tres en Raya") }
                Button(
                    onClick = { tab = 1 },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Memoria") }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (tab == 0) {
                TicTacToeGame(modifier = Modifier.fillMaxSize())
            } else {
                MemoryGame(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private val WIN_LINES = listOf(
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
    listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
    listOf(0, 4, 8), listOf(2, 4, 6)
)

private fun ticTacToeWinner(board: List<String>): String? {
    for (line in WIN_LINES) {
        val (a, b, c) = line
        if (board[a].isNotEmpty() && board[a] == board[b] && board[b] == board[c]) return board[a]
    }
    return null
}

@Composable
private fun TicTacToeGame(modifier: Modifier = Modifier) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    var turn by remember { mutableStateOf("X") }
    var vsCpu by remember { mutableStateOf(true) }
    var winsX by remember { mutableIntStateOf(0) }
    var winsO by remember { mutableIntStateOf(0) }
    var draws by remember { mutableIntStateOf(0) }

    val winner = ticTacToeWinner(board)
    val isDraw = winner == null && board.all { it.isNotEmpty() }

    // La maquina juega con O despues de un momento breve.
    LaunchedEffect(board, turn, vsCpu, winner) {
        if (vsCpu && turn == "O" && winner == null && board.any { it.isEmpty() }) {
            delay(500)
            val empty = board.indices.filter { board[it].isEmpty() }
            if (empty.isNotEmpty()) {
                val pick = empty.random()
                board = board.toMutableList().also { it[pick] = "O" }
                turn = "X"
            }
        }
    }

    LaunchedEffect(winner, isDraw) {
        if (winner == "X") winsX++
        if (winner == "O") winsO++
        if (isDraw) draws++
    }

    fun reset() {
        board = List(9) { "" }
        turn = "X"
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = when {
                winner != null -> "¡Ganó $winner!"
                isDraw -> "Empate"
                else -> "Turno: $turn"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("X: $winsX   O: $winsO   Empates: $draws", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = { reset() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reiniciar")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { vsCpu = true; reset() }, shape = RoundedCornerShape(12.dp)) {
                Text("Contra la máquina")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = { vsCpu = false; reset() }, shape = RoundedCornerShape(12.dp)) {
                Text("2 jugadores")
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            for (row in 0..2) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    for (col in 0..2) {
                        val idx = row * 3 + col
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = board[idx].isEmpty() && winner == null && !isDraw) {
                                    if (vsCpu && turn == "O") return@clickable
                                    board = board.toMutableList().also { it[idx] = turn }
                                    turn = if (turn == "X") "O" else "X"
                                }
                        ) {
                            Text(
                                text = board[idx],
                                fontSize = 44.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (board[idx] == "X") MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        }
        if (winner != null || isDraw) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = { reset() }, shape = RoundedCornerShape(12.dp)) {
                Text("Jugar de nuevo")
            }
        }
    }
}

private val MEMORY_EMOJIS = listOf("🐱", "🎵", "🌙", "⭐", "🎸", "🍕", "🚀", "🎧")

@Composable
private fun MemoryGame(modifier: Modifier = Modifier) {
    var cards by remember { mutableStateOf((MEMORY_EMOJIS + MEMORY_EMOJIS).shuffled()) }
    var flipped by remember { mutableStateOf(setOf<Int>()) }
    var matched by remember { mutableStateOf(setOf<Int>()) }
    var moves by remember { mutableIntStateOf(0) }
    var lock by remember { mutableStateOf(false) }

    val won = matched.size == cards.size

    fun reset() {
        cards = (MEMORY_EMOJIS + MEMORY_EMOJIS).shuffled()
        flipped = emptySet()
        matched = emptySet()
        moves = 0
        lock = false
    }

    // Si hay dos cartas volteadas y no son pareja, se voltean de nuevo.
    LaunchedEffect(flipped) {
        if (flipped.size == 2) {
            val (a, b) = flipped.toList()
            if (cards[a] == cards[b]) {
                matched = matched + a + b
                flipped = emptySet()
            } else {
                lock = true
                delay(800)
                flipped = emptySet()
                lock = false
            }
        }
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (won) "¡Lo lograste! 🎉" else "Movimientos: $moves",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = { reset() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Reiniciar")
            }
        }
        Text(
            text = "Toca dos cartas y encuentra las parejas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(cards.size) { idx ->
                val faceUp = idx in flipped || idx in matched
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (faceUp) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clickable(enabled = !lock && !faceUp && !won) {
                            if (flipped.size < 2) {
                                flipped = flipped + idx
                                if (flipped.size == 1) moves++
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = if (faceUp) cards[idx] else "🐾",
                            fontSize = 30.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        if (won) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = { reset() }, shape = RoundedCornerShape(12.dp)) {
                Text("Jugar de nuevo")
            }
        }
    }
}

package com.meuplayer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meuplayer.app.MusicViewModel
import com.meuplayer.app.Track
import java.util.Calendar
import kotlin.random.Random

private val monthNames = listOf(
    "janeiro", "fevereiro", "março", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)
private val monthShort = listOf(
    "JAN", "FEV", "MAR", "ABR", "MAI", "JUN", "JUL", "AGO", "SET", "OUT", "NOV", "DEZ",
)

/** Tudo que precisa sobreviver quando você abre um álbum/artista e volta (aba, posição das listas). */
class AppState(
    val main: PagerState,
    val library: LibraryState,
    val ranking: LazyListState,
    val discover: LazyListState,
    val games: LazyListState,
    val history: LazyListState,
) {
    /** Mais ouvidas: 0 = este mês, 1 = este ano, 2 = histórico. */
    var rankMode by mutableIntStateOf(0)

    /** Discover: muda quando você pede para sortear de novo. */
    var discoverSeed by mutableIntStateOf(1)

    /** Histórico: ano escolhido (0 = o mais recente) e mês (0 = ano todo, 1..12). */
    var histYear by mutableIntStateOf(0)
    var histMonth by mutableIntStateOf(0)
}

@Composable
fun rememberAppState(): AppState {
    val main = rememberPagerState(pageCount = { 4 })
    val library = rememberLibraryState()
    val ranking = rememberLazyListState()
    val discover = rememberLazyListState()
    val games = rememberLazyListState()
    val history = rememberLazyListState()
    return remember { AppState(main, library, ranking, discover, games, history) }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Box(
        Modifier
            .background(if (selected) Color.White else palette.bar, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            color = if (selected) palette.bg else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
private fun EmptyText(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, color = Muted, textAlign = TextAlign.Center)
    }
}

/** Todas as músicas ouvidas neste mês ou neste ano, da mais para a menos tocada (sem limite de 200). */
@Composable
fun RankingPage(vm: MusicViewModel, st: AppState) {
    val ranked = remember(vm.counts, vm.library, st.rankMode) {
        val map = if (st.rankMode == 0) vm.counts.month else vm.counts.year
        if (st.rankMode == 2) return@remember emptyList<Pair<Track, Int>>()
        vm.library.tracks
            .mapNotNull { t -> map[t.fileKey]?.takeIf { it > 0 }?.let { n -> t to n } }
            .sortedByDescending { it.second }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("ESTE MÊS", st.rankMode == 0) { st.rankMode = 0 }
            Chip("ESTE ANO", st.rankMode == 1) { st.rankMode = 1 }
            Chip("HISTÓRICO", st.rankMode == 2) { st.rankMode = 2 }
        }
        if (st.rankMode == 2) {
            Box(Modifier.weight(1f).fillMaxWidth()) { HistoryPage(vm, st) }
        } else if (ranked.isEmpty()) {
            EmptyText(
                "Ainda não há plays " +
                    (if (st.rankMode == 0) "neste mês" else "neste ano") +
                    ".\nUma música só conta quando você ouve 90% dela.",
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = st.ranking) {
                itemsIndexed(ranked, key = { _, p -> p.first.id }) { i, pair ->
                    TrackRow(
                        track = pair.first,
                        current = vm.currentTrackId == pair.first.id,
                        onClick = { vm.play(ranked.map { it.first }, i) },
                        index = i + 1,
                        showArt = true,
                        plays = pair.second,
                    )
                }
            }
        }
    }
}

/** Discover: por enquanto, as músicas menos ouvidas de todos os tempos (com um sorteio nos empates). */
@Composable
fun DiscoverPage(vm: MusicViewModel, st: AppState) {
    val picks = remember(vm.library, vm.counts, st.discoverSeed) {
        val rnd = Random(st.discoverSeed)
        vm.library.tracks
            .shuffled(rnd)
            .sortedBy { vm.counts.total[it.fileKey] ?: 0 }
            .take(40)
    }
    if (picks.isEmpty()) {
        EmptyText("Nada para redescobrir ainda.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = st.discover) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Redescubra", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Por enquanto: as músicas que você menos ouviu. Com o tempo, entram também as que você ouvia muito e abandonou.",
                    color = Color(0xCCFFFFFF),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("TOCAR TUDO", false) { vm.play(picks, 0) }
                    Chip("SORTEAR OUTRAS", false) { st.discoverSeed = st.discoverSeed + 1 }
                }
            }
        }
        itemsIndexed(picks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                current = vm.currentTrackId == track.id,
                onClick = { vm.play(picks, index) },
                trailing = (vm.counts.total[track.fileKey] ?: 0).toString(),
            )
        }
    }
}

/** Jogos: por enquanto, as coroadas do mês. */
@Composable
fun GamesPage(vm: MusicViewModel, st: AppState) {
    val palette = LocalPalette.current
    val crownedTracks = vm.crownedThisMonth()
    val month = Calendar.getInstance().get(Calendar.MONTH)

    LazyColumn(Modifier.fillMaxSize(), state = st.games) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    "Coroadas de ${monthNames[month]}",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Meta: 15 plays no mês. Para coroar, segure uma música e escolha \"Marcar como coroada do mês\".",
                    color = Color(0xCCFFFFFF),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (crownedTracks.isEmpty()) {
            item {
                Text(
                    "Nenhuma coroada neste mês ainda.",
                    color = Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        } else {
            itemsIndexed(crownedTracks, key = { _, t -> t.id }) { index, track ->
                val n = vm.counts.month[track.fileKey] ?: 0
                TrackRow(
                    track = track,
                    current = vm.currentTrackId == track.id,
                    onClick = { vm.play(crownedTracks, index) },
                    trailing = if (n >= 15) "Meta cumprida · $n" else "$n/15",
                )
            }
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .background(palette.bar, RoundedCornerShape(12.dp))
                    .padding(16.dp),
            ) {
                Text("Em breve", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Faltam no mês, Em risco, Jogo A–Z e os contadores do alfabeto chegam nas próximas versões.",
                    color = Color(0xCCFFFFFF),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Histórico: as mais ouvidas de cada ano e de cada mês (a partir do que o app registrou). */
@Composable
fun HistoryPage(vm: MusicViewModel, st: AppState) {
    val years = remember(vm.plays) {
        val cal = Calendar.getInstance()
        vm.plays
            .map {
                cal.timeInMillis = it.time
                cal.get(Calendar.YEAR)
            }
            .distinct()
            .sortedDescending()
    }
    if (years.isEmpty()) {
        EmptyText("O histórico aparece aqui conforme você ouve músicas (90% de cada uma).")
        return
    }
    val year = if (st.histYear in years) st.histYear else years.first()
    val month = st.histMonth

    val ranked = remember(vm.plays, vm.library, year, month) {
        val cal = Calendar.getInstance()
        val counts = HashMap<String, Int>()
        for (p in vm.plays) {
            cal.timeInMillis = p.time
            if (cal.get(Calendar.YEAR) == year && (month == 0 || cal.get(Calendar.MONTH) + 1 == month)) {
                counts[p.key] = (counts[p.key] ?: 0) + 1
            }
        }
        counts.entries
            .mapNotNull { e -> vm.library.trackByFileKey[e.key]?.let { t -> t to e.value } }
            .sortedByDescending { it.second }
    }
    val total = ranked.sumOf { it.second }

    LazyColumn(Modifier.fillMaxSize(), state = st.history) {
        item {
            Column(Modifier.padding(vertical = 10.dp)) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    years.forEach { y ->
                        Chip(y.toString(), y == year) {
                            st.histYear = y
                            st.histMonth = 0
                        }
                    }
                }
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Chip("ANO TODO", month == 0) { st.histMonth = 0 }
                    monthShort.forEachIndexed { i, label ->
                        Chip(label, month == i + 1) { st.histMonth = i + 1 }
                    }
                }
                Text(
                    (if (month == 0) "$year" else "${monthNames[month - 1]} de $year") +
                        " · $total plays · ${ranked.size} músicas",
                    color = Color(0xCCFFFFFF),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        if (ranked.isEmpty()) {
            item {
                Text(
                    "Nenhum play nesse período.",
                    color = Muted,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        } else {
            itemsIndexed(ranked, key = { _, p -> p.first.id }) { i, pair ->
                TrackRow(
                    track = pair.first,
                    current = vm.currentTrackId == pair.first.id,
                    onClick = { vm.play(ranked.map { it.first }, i) },
                    index = i + 1,
                    showArt = true,
                    plays = pair.second,
                )
            }
        }
    }
}

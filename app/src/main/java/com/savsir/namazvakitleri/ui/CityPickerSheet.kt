package com.savsir.namazvakitleri.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.savsir.namazvakitleri.data.Ilce
import com.savsir.namazvakitleri.data.PrayerRepository.Companion.norm
import com.savsir.namazvakitleri.data.SavedCity
import com.savsir.namazvakitleri.data.Sehir
import com.savsir.namazvakitleri.data.Ulke
import com.savsir.namazvakitleri.data.toTitleTr
import kotlinx.coroutines.CancellationException

private data class PickItem(val id: String, val name: String, val searchKey: String)

private sealed interface Step {
    data object Country : Step
    data class City(val ulke: Ulke) : Step
    data class District(val ulke: Ulke, val sehir: Sehir) : Step
}

/** Diyanet'in ülke → şehir → ilçe listelerinden sabit konum seçici. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CityPickerSheet(
    loadUlkeler: suspend () -> List<Ulke>,
    loadSehirler: suspend (String) -> List<Sehir>,
    loadIlceler: suspend (String) -> List<Ilce>,
    onDismiss: () -> Unit,
    onPick: (SavedCity) -> Unit,
) {
    var step by remember { mutableStateOf<Step>(Step.Country) }
    var query by remember { mutableStateOf("") }

    fun back() {
        query = ""
        step = when (val s = step) {
            Step.Country -> Step.Country
            is Step.City -> Step.Country
            is Step.District -> Step.City(s.ulke)
        }
    }
    BackHandler(enabled = step != Step.Country) { back() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxHeight(0.92f).padding(horizontal = 20.dp)) {
            // Başlık
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                if (step != Step.Country) {
                    FilledTonalIconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Geri")
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        when (step) {
                            Step.Country -> "Ülke seçin"
                            is Step.City -> "Şehir seçin"
                            is Step.District -> "İlçe seçin"
                        },
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                    )
                    val crumbs = when (val s = step) {
                        Step.Country -> null
                        is Step.City -> s.ulke.ad.toTitleTr()
                        is Step.District -> "${s.ulke.ad.toTitleTr()} › ${s.sehir.ad.toTitleTr()}"
                    }
                    if (crumbs != null) {
                        Text(
                            crumbs,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Arama
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Ara") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Temizle") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState.depth > initialState.depth
                    (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                label = "pickerStep",
                modifier = Modifier.weight(1f),
            ) { current ->
                StepList(
                    step = current,
                    query = query,
                    load = {
                        when (current) {
                            Step.Country -> loadUlkeler()
                                // Türkiye en üstte
                                .sortedBy { if (it.ad.norm() == "TURKIYE") 0 else 1 }
                                .map { PickItem(it.id, it.ad.toTitleTr(), it.ad.norm() + " " + it.adEn.norm()) }
                            is Step.City -> loadSehirler(current.ulke.id)
                                .map { PickItem(it.id, it.ad.toTitleTr(), it.ad.norm() + " " + it.adEn.norm()) }
                            is Step.District -> loadIlceler(current.sehir.id)
                                // İl merkezi en üstte
                                .sortedBy { if (it.ad.norm() == current.sehir.ad.norm()) 0 else 1 }
                                .map { PickItem(it.id, it.ad.toTitleTr(), it.ad.norm() + " " + it.adEn.norm()) }
                        }
                    },
                    onSelect = { item, raw ->
                        query = ""
                        when (current) {
                            Step.Country -> step = Step.City(raw as Ulke)
                            is Step.City -> step = Step.District(current.ulke, raw as Sehir)
                            is Step.District -> {
                                val ilce = raw as Ilce
                                onPick(SavedCity(ilce.id, ilce.ad, current.sehir.ad, current.ulke.ad))
                            }
                        }
                    },
                    raw = { id ->
                        // Seçilen öğenin ham Diyanet nesnesi (sonraki adım için)
                        when (current) {
                            Step.Country -> loadUlkeler().first { it.id == id }
                            is Step.City -> loadSehirler(current.ulke.id).first { it.id == id }
                            is Step.District -> loadIlceler(current.sehir.id).first { it.id == id }
                        }
                    },
                )
            }
        }
    }
}

private val Step.depth: Int
    get() = when (this) {
        Step.Country -> 0
        is Step.City -> 1
        is Step.District -> 2
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepList(
    step: Step,
    query: String,
    load: suspend () -> List<PickItem>,
    raw: suspend (String) -> Any,
    onSelect: (PickItem, Any) -> Unit,
) {
    var items by remember(step) { mutableStateOf<List<PickItem>?>(null) }
    var error by remember(step) { mutableStateOf<String?>(null) }
    var attempt by remember(step) { mutableIntStateOf(0) }
    var pending by remember(step) { mutableStateOf<PickItem?>(null) }

    LaunchedEffect(step, attempt) {
        error = null
        try {
            items = load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Liste alınamadı"
        }
    }
    // Seçilen öğenin ham nesnesi bellekteki listeden alınır (ağa çıkmaz)
    LaunchedEffect(pending) {
        pending?.let { item -> onSelect(item, raw(item.id)) }
    }

    val list = items
    when {
        error != null -> Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                "Liste alınamadı. İnternet bağlantınızı kontrol edin.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = { attempt++ }) { Text("Tekrar dene") }
        }
        list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator(Modifier.size(56.dp))
        }
        else -> {
            val q = query.norm()
            val filtered = if (q.isEmpty()) list else list.filter { q in it.searchKey }
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Sonuç yok", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { index, item ->
                        Surface(
                            onClick = { pending = item },
                            shape = groupedShape(index, filtered.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            ) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                if (step !is Step.District) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

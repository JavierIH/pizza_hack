package dev.javierih.pizzahack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.javierih.pizzahack.BuildConfig
import dev.javierih.pizzahack.data.Chain
import dev.javierih.pizzahack.data.Channel
import dev.javierih.pizzahack.data.Deal
import dev.javierih.pizzahack.data.Location
import dev.javierih.pizzahack.data.Release
import dev.javierih.pizzahack.data.Site
import dev.javierih.pizzahack.data.SizeFit
import dev.javierih.pizzahack.data.Source
import dev.javierih.pizzahack.data.Zone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class UiState(
    val deals: List<Deal> = emptyList(),     // already filtered + sorted
    val totalCount: Int = 0,
    val usedIds: Set<String> = emptySet(),
    val chain: Chain? = null,
    val onlyMedium: Boolean = true,
    val hideOtherZones: Boolean = true,
    val onlyCodes: Boolean = false,
    val onlyDelivery: Boolean = true,
    val onlyPriced: Boolean = true,
    val sites: Set<Site> = Site.entries.toSet(),
    val location: Location = Location.DEFAULT,
    val scanning: Boolean = false,
    val lastScan: Long = 0,
    val log: List<String> = emptyList(),
    val version: String = BuildConfig.VERSION_NAME,
    val update: Release? = null,             // newer release on GitHub, if any
    val updateStatus: String? = null,        // "DESCARGANDO 40%", errors…; null when idle
)

interface Actions {
    fun scan()
    fun selectChain(c: Chain?)
    fun toggleMedium()
    fun toggleZones()
    fun toggleCodes()
    fun toggleDelivery()
    fun copy(code: String)
    fun open(url: String)
    fun findStore(c: Chain)
    fun toggleUsed(id: String)
    fun toggleSite(site: Site)
    fun setLocation(loc: Location)
    fun update() {}
    fun togglePriced() {}
}

@Composable
fun MainScreen(state: UiState, actions: Actions, animate: Boolean = true) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Neon.Void)
            .neonGrid()
            .crt()
    ) {
        LazyColumn(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(state, actions, animate) }
            item { ChainTabs(state, actions) }
            item { Toggles(state, actions) }
            if (state.deals.isEmpty()) {
                item { EmptyState(state) }
            }
            items(state.deals, key = { it.id }) { deal ->
                DealCard(deal, used = deal.id in state.usedIds, actions = actions)
            }
            item { StoresPanel(state, actions) }
            item { SourcesPanel(state, actions) }
            item { LogPanel(state) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ------------------------------------------------------------------ header

@Composable
private fun Header(state: UiState, actions: Actions, animate: Boolean) {
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Magenta, Neon.Panel).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelPizza(40.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                GlitchText("PIZZA//HACK", Type.Logo, animate = animate)
                Spacer(Modifier.height(4.dp))
                Text("CODE SCANNER v${state.version}", style = Type.PixelSmall, color = Neon.Cyan)
            }
        }
        state.update?.let { r -> UpdateBanner(r, state.updateStatus, actions) }
        Spacer(Modifier.height(4.dp))
        var editing by remember { mutableStateOf(false) }
        Row(Modifier.clickable { editing = !editing }) {
            TermLine("> TARGET", state.location.label, Neon.Acid)
            Text(if (editing) "  [-]" else "  [EDITAR]", style = Type.Term, color = Neon.Dim)
        }
        if (editing) LocationEditor(state.location) { loc -> editing = false; actions.setLocation(loc) }
        TermLine("> PAYLOAD", if (state.onlyDelivery) "PIZZA MEDIANA @ DOMICILIO" else "PIZZA MEDIANA", Neon.Yellow)
        TermLine("> UPLINK", Site.entries.filter { it in state.sites }.joinToString(" · ") { it.label.lowercase() }.ifEmpty { "OFFLINE" }, Neon.Cyan)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val when_ = if (state.lastScan == 0L) "NUNCA" else ago(state.lastScan)
            Text("> LAST SCAN ", style = Type.Term, color = Neon.Dim)
            Text("$when_ · ${state.deals.size}/${state.totalCount} HITS", style = Type.Term, color = Neon.Text)
            Spacer(Modifier.width(4.dp))
            BlinkingCursor(Type.Term, animate = animate)
        }
        Spacer(Modifier.height(6.dp))
        PixelButton(
            if (state.scanning) "SCANNING…" else "▶ SCAN",
            color = if (state.scanning) Neon.Dim else Neon.Acid,
            modifier = Modifier.fillMaxWidth(),
            big = true,
        ) { if (!state.scanning) actions.scan() }
    }
}

@Composable
private fun UpdateBanner(r: Release, status: String?, actions: Actions) {
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Yellow, Neon.Void, px = 2.dp).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TermLine("> UPDATE", "v${r.version} DISPONIBLE", Neon.Yellow)
        if (status != null) Text(status, style = Type.Term, color = Neon.Text)
        val busy = status != null && !status.startsWith("ERROR")
        PixelButton(
            if (busy) "ACTUALIZANDO…" else ">> ACTUALIZAR A v${r.version}",
            color = if (busy) Neon.Dim else Neon.Yellow,
            modifier = Modifier.fillMaxWidth(),
        ) { if (!busy) actions.update() }
    }
}

@Composable
private fun LocationEditor(current: Location, onSave: (Location) -> Unit) {
    var city by remember { mutableStateOf(current.city) }
    var cp by remember { mutableStateOf(current.postalCode) }
    var region by remember { mutableStateOf(current.region) }
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Acid, Neon.Void, px = 2.dp).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Field("CIUDAD", city, KeyboardType.Text) { city = it }
        Field("C.P.", cp, KeyboardType.Number) { cp = it.filter(Char::isDigit).take(5) }
        Field("REGIÓN", region, KeyboardType.Text) { region = it }
        Text("Región: provincia o comunidad (sus ofertas cuentan como TU ZONA).", style = Type.TermSmall)
        PixelButton(
            "GUARDAR + SCAN",
            color = if (city.isBlank()) Neon.Dim else Neon.Acid,
            modifier = Modifier.fillMaxWidth(),
        ) { if (city.isNotBlank()) onSave(Location(city.trim(), cp.trim(), region.trim())) }
    }
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType, onChange: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label>", style = Type.Term, color = Neon.Dim, modifier = Modifier.width(72.dp))
        BasicTextField(
            value, onChange,
            singleLine = true,
            textStyle = Type.Term.copy(color = Neon.Acid),
            cursorBrush = SolidColor(Neon.Acid),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, keyboardType = type),
            modifier = Modifier.weight(1f).pixelBorder(Neon.Grid, Neon.Panel, px = 2.dp).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun TermLine(label: String, value: String, color: Color) {
    Row {
        Text("$label ", style = Type.Term, color = Neon.Dim)
        Text(value, style = Type.Term, color = color)
    }
}

// ------------------------------------------------------------------ filters

@Composable
private fun ChainTabs(state: UiState, actions: Actions) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Tab("ALL", Neon.Magenta, state.chain == null) { actions.selectChain(null) }
        Chain.entries.forEach { c ->
            Tab(c.short, Color(c.color), state.chain == c) { actions.selectChain(c) }
        }
    }
}

@Composable
private fun Tab(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .pixelBorder(color, if (selected) color else Neon.Panel, px = 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, style = Type.Pixel, color = if (selected) Neon.Void else color)
    }
}

@Composable
private fun Toggles(state: UiState, actions: Actions) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Toggle("SOLO A DOMICILIO", state.onlyDelivery, actions::toggleDelivery)
        Toggle("SOLO MEDIANAS / GENERAL", state.onlyMedium, actions::toggleMedium)
        Toggle("OCULTAR OTRAS CIUDADES", state.hideOtherZones, actions::toggleZones)
        Toggle("SOLO CON CÓDIGO", state.onlyCodes, actions::toggleCodes)
        Toggle("SOLO CON PRECIO", state.onlyPriced, actions::togglePriced)
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (on) "[■]" else "[ ]", style = Type.Term, color = if (on) Neon.Acid else Neon.Dim)
        Spacer(Modifier.width(8.dp))
        Text(label, style = Type.Term, color = if (on) Neon.Text else Neon.Dim)
    }
}

// ------------------------------------------------------------------ deal card

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DealCard(deal: Deal, used: Boolean, actions: Actions) {
    var expanded by remember { mutableStateOf(false) }
    val chainColor = Color(deal.chain.color)
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (used) 0.45f else 1f)
            .pixelBorder(chainColor, Neon.Panel)
            .clickable { expanded = !expanded }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // tag row
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Chip(deal.chain.short, Neon.Void, chainColor)
            Chip(deal.source.tag, sourceColor(deal.source))
            Chip(deal.size.tag, sizeColor(deal.size))
            Chip(deal.zone.tag, zoneColor(deal.zone))
            deal.channel.tag?.let { Chip(it, if (deal.channel == Channel.DELIVERY) Neon.Acid else Neon.Orange) }
            if (deal.verified) Chip("✓ OK", Neon.Acid)
        }

        Row(verticalAlignment = Alignment.Top) {
            Text(
                deal.title,
                style = Type.Term,
                color = Neon.Text,
                modifier = Modifier.weight(1f),
                maxLines = if (expanded) 8 else 3,
                overflow = TextOverflow.Ellipsis,
            )
            deal.priceLabel?.let {
                Spacer(Modifier.width(10.dp))
                Text(it, style = Type.PixelBig, color = Neon.Yellow)
            }
        }

        if (deal.code != null) CodeBox(deal.code, chainColor) { actions.copy(deal.code) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(expiryLabel(deal), style = Type.TermSmall, color = expiryColor(deal))
            deal.temperature?.let {
                Spacer(Modifier.width(12.dp))
                Text("${it}°", style = Type.TermSmall, color = heatColor(it))
            }
            Spacer(Modifier.weight(1f))
            Text(if (expanded) "[-]" else "[+]", style = Type.TermSmall, color = Neon.Dim)
        }

        if (expanded) {
            deal.details?.let {
                Text(it, style = Type.TermSmall.copy(color = Neon.Text.copy(alpha = 0.8f)))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton("FUENTE", Neon.Cyan) { actions.open(deal.url) }
                PixelButton("PEDIR", Neon.Magenta) { actions.open(deal.chain.website) }
                PixelButton(if (used) "RESTAURAR" else "USADO", Neon.Dim) { actions.toggleUsed(deal.id) }
            }
        }
    }
}

@Composable
private fun CodeBox(code: String, color: Color, onCopy: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Neon.Void)
            .drawBehind {
                drawRect(
                    color,
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                )
            }
            .clickable(onClick = onCopy)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("CODE>", style = Type.PixelSmall, color = Neon.Dim)
        Spacer(Modifier.width(10.dp))
        Text(code, style = Type.PixelBig, color = Neon.Acid, modifier = Modifier.weight(1f))
        Text("[COPY]", style = Type.Pixel, color = color)
    }
}

@Composable
private fun Chip(text: String, color: Color, fill: Color? = null) {
    Box(
        Modifier
            .background(fill ?: Color.Transparent)
            .drawBehind { if (fill == null) drawRect(color, style = Stroke(2.dp.toPx())) }
            .padding(horizontal = 6.dp, vertical = 5.dp)
    ) {
        Text(text, style = Type.PixelSmall, color = color)
    }
}

@Composable
fun PixelButton(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .pixelBorder(color, Neon.PanelHi, px = 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (big) 16.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (big) Type.PixelBig else Type.PixelSmall, color = color)
    }
}

// ------------------------------------------------------------------ bottom panels

@Composable
private fun EmptyState(state: UiState) {
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Dim, Neon.Panel).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (state.scanning) "ESCANEANDO…" else "NO SIGNAL", style = Type.PixelBig, color = Neon.Magenta)
        Text(
            if (state.lastScan == 0L) "Pulsa ▶ SCAN para buscar descuentos." else "Ningún descuento con estos filtros.",
            style = Type.Term,
        )
    }
}

@Composable
private fun StoresPanel(state: UiState, actions: Actions) {
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Cyan, Neon.Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("// ZONA ${state.location.label}", style = Type.Pixel, color = Neon.Cyan)
        Text(
            "Los cupones de cadena valen en \"tiendas adheridas\". Comprueba que tu local los acepta:",
            style = Type.TermSmall.copy(color = Neon.Text.copy(alpha = 0.8f)),
        )
        Chain.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { c ->
                    PixelButton("⌖ ${c.short} CERCA", Color(c.color), Modifier.weight(1f)) { actions.findStore(c) }
                }
            }
        }
    }
}

@Composable
private fun SourcesPanel(state: UiState, actions: Actions) {
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Magenta, Neon.Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("// FUENTES", style = Type.Pixel, color = Neon.Magenta)
        Spacer(Modifier.height(6.dp))
        Site.entries.forEach { site ->
            Toggle("${site.label}  ${siteHint(site)}", site in state.sites) { actions.toggleSite(site) }
        }
    }
}

private fun siteHint(s: Site) = when (s) {
    Site.CHOLLOMETRO -> "cupones · chollos · recopilatorios"
    Site.PICODI -> "promos verificadas"
    Site.DISCOUP -> "promos con caducidad"
    Site.TELEGRAM -> "@chollometro @chollos @descuentos (6 meses)"
}

@Composable
private fun LogPanel(state: UiState) {
    if (state.log.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().pixelBorder(Neon.Grid, Neon.Void, px = 2.dp).clickable { open = !open }.padding(12.dp)
    ) {
        Text("$ tail scan.log ${if (open) "[-]" else "[+]"}", style = Type.TermSmall, color = Neon.Acid)
        if (open) state.log.forEach { Text(it, style = Type.TermSmall) }
    }
}

// ------------------------------------------------------------------ helpers

private fun sourceColor(s: Source) = when (s) {
    Source.COUPON_PAGE -> Neon.Cyan; Source.COMMUNITY -> Neon.Magenta; Source.ROUNDUP -> Neon.Orange
    Source.PICODI -> Neon.Acid; Source.DISCOUP -> Neon.Yellow; Source.TELEGRAM -> Neon.Cyan
}
private fun sizeColor(s: SizeFit) = when (s) {
    SizeFit.MEDIUM -> Neon.Acid; SizeFit.GENERIC -> Neon.Yellow; SizeFit.OTHER -> Neon.Dim
}
private fun zoneColor(z: Zone) = when (z) {
    Zone.NATIONAL -> Neon.Cyan; Zone.LOCAL -> Neon.Acid; Zone.UNKNOWN -> Neon.Orange; Zone.ELSEWHERE -> Neon.Red
}
private fun heatColor(t: Int) = when {
    t >= 500 -> Neon.Red; t >= 150 -> Neon.Orange; t >= 0 -> Neon.Yellow; else -> Neon.Cyan
}

private fun expiryLabel(d: Deal): String {
    if (d.expiresAt == null && d.postedAt != null) {
        val date = SimpleDateFormat("dd/MM", Locale("es", "ES")).format(Date(d.postedAt))
        val ago = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - d.postedAt)
        return "PUBLICADO $date · HACE ${ago}d"
    }
    val e = d.expiresAt ?: return "EN CURSO"
    val days = TimeUnit.MILLISECONDS.toDays(e - System.currentTimeMillis())
    val date = SimpleDateFormat("dd/MM", Locale("es", "ES")).format(Date(e))
    return when {
        days < 1 -> "EXP HOY $date"
        days < 2 -> "EXP MAÑANA $date"
        else -> "EXP $date · ${days}d"
    }
}
private fun expiryColor(d: Deal): Color {
    if (d.expiresAt == null && d.postedAt != null) {
        val ago = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - d.postedAt)
        return if (ago > 60) Neon.Orange else Neon.Dim   // old message: code may be dead
    }
    val e = d.expiresAt ?: return Neon.Dim
    val days = TimeUnit.MILLISECONDS.toDays(e - System.currentTimeMillis())
    return if (days < 2) Neon.Red else if (days < 5) Neon.Orange else Neon.Dim
}

private fun ago(t: Long): String {
    val m = TimeUnit.MILLISECONDS.toMinutes(System.currentTimeMillis() - t)
    return when {
        m < 1 -> "AHORA"; m < 60 -> "HACE ${m}m"; m < 1440 -> "HACE ${m / 60}h"; else -> "HACE ${m / 1440}d"
    }
}


package com.adgenius.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFFF7F1FF)
private val Violet = Color(0xFF9B7BFF)
private val PurpleDeep = Color(0xFF32145F)
private val Pink = Color(0xFFFF6FB5)
private val Mint = Color(0xFF57E0C0)
private val Amber = Color(0xFFFFC66D)
private val Muted = Color(0xFFB9A9D2)
private val Canvas = Color(0xFF10091F)
private val Line = Color(0xFF493263)
private val SoftViolet = Color(0xFF2B1B43)
private val SoftMint = Color(0xFF183A38)

private data class PriceSource(val title: String, val url: String)
private data class Ad(
    val title: String,
    val body: String,
    val tags: String,
    val channel: String,
    val date: String,
    val priceResearch: String = "",
    val sources: List<PriceSource> = emptyList()
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AdGeniusApp() }
    }
}

@Composable
private fun AdGeniusApp() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var product by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableStateOf("Instagram") }
    var tone by rememberSaveable { mutableStateOf("Persuasivo") }
    var history by remember { mutableStateOf(loadAds(ctx)) }
    var currentPlanCode by remember { mutableStateOf("free") }
    var currentPlanEnd by remember { mutableStateOf("") }
    var signedIn by remember { mutableStateOf(SupabaseRepository.currentUserId(ctx) != null) }
    var latest by remember { mutableStateOf<Ad?>(null) }
    var generating by remember { mutableStateOf(false) }
    var savingMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        photo = it?.toString()
    }
    val copyText: (String) -> Unit = { text ->
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(ctx, "Copiado para a área de transferência", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(signedIn) {
        if (signedIn) {
            runCatching {
                withContext(Dispatchers.IO) { SupabaseRepository.loadAds(ctx) }
            }.onSuccess { remote ->
                history = (0 until remote.length()).map { i ->
                    val item = remote.getJSONObject(i)
                    Ad(
                        item.optString("title"), item.optString("body"),
                        item.optString("tags"), item.optString("channel"),
                        item.optString("created_at").take(16).replace("T", " ")
                    )
                }
                saveAds(ctx, history)
            }.onFailure {
                Toast.makeText(ctx, "Não foi possível sincronizar o histórico agora.", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(signedIn) {
        if (signedIn) {
            runCatching {
                withContext(Dispatchers.IO) { SupabaseRepository.loadSubscription(ctx) }
            }.onSuccess { subscription ->
                currentPlanCode = subscription.optString("plan_code", "free").ifBlank { "free" }
                currentPlanEnd = subscription.optString("current_period_end")
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Violet, onPrimary = Color.White, secondary = Mint,
            background = Canvas, surface = Color(0xFF211532), onSurface = Ink,
            error = Color(0xFFFF8A9A)
        ),
        typography = Typography(
            headlineLarge = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
            titleLarge = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
    ) {
        if (!signedIn) {
            AuthScreen { signedIn = true }
            return@MaterialTheme
        }

        Scaffold(
            containerColor = Canvas,
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF1B102B), contentColor = Ink, tonalElevation = 10.dp) {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Rounded.AutoAwesome, null) },
                        label = { Text("Criar") }
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.Rounded.FolderOpen, null) },
                        label = { Text("Meus anúncios") }
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Rounded.WorkspacePremium, null) },
                        label = { Text("Planos") }
                    )
                    NavigationBarItem(
                        selected = tab == 3, onClick = { tab = 3 },
                        icon = { Icon(Icons.Rounded.Settings, null) },
                        label = { Text("Config.") }
                    )
                }
            }
        ) { padding ->
            when (tab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(15.dp)
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandHeader("ESTÚDIO DE CRIAÇÃO")
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                SupabaseRepository.signOut(ctx)
                                signedIn = false
                            }) { Icon(Icons.Rounded.Logout, "Sair", tint = Muted) }
                        }
                    }
                    item { HeroBanner() }
                    item {
                        SectionHeading("Vamos criar seu anúncio?", "Preencha o básico. A IA cuida da primeira versão.")
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FieldLabel("FOTO DO PRODUTO", "Opcional")
                            Surface(
                                modifier = Modifier.fillMaxWidth().height(174.dp).clickable { picker.launch("image/*") },
                                shape = RoundedCornerShape(22.dp),
                                color = Color(0xFF211532),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Line)
                            ) {
                                if (photo != null) {
                                    Box {
                                        AsyncImage(
                                            Uri.parse(photo), "Foto do produto",
                                            Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                                        )
                                        Surface(
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                                                .clickable { photo = null },
                                            color = Ink.copy(alpha = .88f), shape = CircleShape
                                        ) {
                                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.DeleteOutline, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("Remover", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                } else {
                                    Column(
                                        Modifier.fillMaxSize().background(
                                            Brush.linearGradient(listOf(Color(0xFFF1EDFF), Color(0xFFFFF0F7)))
                                        ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFF211532)), contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Violet, modifier = Modifier.size(25.dp))
                                        }
                                        Spacer(Modifier.height(9.dp))
                                        Text("Adicionar foto do produto", color = Ink, fontWeight = FontWeight.Bold)
                                        Text("Toque aqui • JPG, PNG ou WEBP", color = Muted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            FieldLabel("NOME DO PRODUTO", "Obrigatório")
                            OutlinedTextField(
                                value = product, onValueChange = { product = it.take(120) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Ex.: Fone Bluetooth Premium") },
                                leadingIcon = { Icon(Icons.Rounded.Inventory2, null, tint = Violet) },
                                singleLine = true, shape = RoundedCornerShape(15.dp),
                                colors = fieldColors()
                            )
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FieldLabel("ONDE VOCÊ VAI ANUNCIAR")
                            ChoiceChips(
                                options = listOf("Instagram", "Facebook", "TikTok", "Shopee"),
                                selected = channel, onSelect = { channel = it }
                            )
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            FieldLabel("DETALHES DO PRODUTO", "Quanto mais contexto, melhor")
                            OutlinedTextField(
                                value = details, onValueChange = { details = it.take(2000) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Preço, público, material, diferenciais, cores, tamanhos...") },
                                minLines = 3, maxLines = 5, shape = RoundedCornerShape(15.dp),
                                colors = fieldColors()
                            )
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FieldLabel("PERSONALIDADE DO TEXTO")
                            ChoiceChips(
                                options = listOf("Persuasivo", "Elegante", "Descontraído", "Urgência"),
                                selected = tone, onSelect = { tone = it }
                            )
                        }
                    }
                    item {
                        Surface(color = SoftMint, shape = RoundedCornerShape(14.dp)) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.TravelExplore, null, tint = Mint)
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    "A IA também tenta pesquisar preços de produtos equivalentes. Valores sem fonte confiável não serão tratados como confirmados.",
                                    color = Color(0xFF276A5B), fontSize = 11.sp, lineHeight = 16.sp
                                )
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                if (generating) return@Button
                                generating = true
                                savingMessage = null
                                val selectedProduct = product.trim()
                                val selectedDetails = details.trim()
                                val selectedChannel = channel
                                val selectedTone = tone
                                val selectedPhoto = photo
                                scope.launch {
                                    try {
                                        val generated = withContext(Dispatchers.IO) {
                                            SupabaseRepository.generateAd(
                                                ctx, selectedProduct, selectedDetails, selectedChannel,
                                                selectedTone, selectedPhoto?.let(Uri::parse), ctx.contentResolver
                                            )
                                        }
                                        val price = generated.optJSONObject("priceResearch")
                                        val sources = mutableListOf<PriceSource>()
                                        val sourceArray = price?.optJSONArray("sources")
                                        if (sourceArray != null) {
                                            for (i in 0 until sourceArray.length()) {
                                                val source = sourceArray.optJSONObject(i) ?: continue
                                                val url = source.optString("url")
                                                if (url.startsWith("https://") || url.startsWith("http://")) {
                                                    sources.add(PriceSource(source.optString("title", "Fonte"), url))
                                                }
                                            }
                                        }
                                        val researchText = price?.let { p ->
                                            buildString {
                                                append(if (p.optBoolean("found")) "Pesquisa de mercado encontrada" else "Pesquisa sem comparáveis confiáveis")
                                                if (p.optString("lowPrice").isNotBlank() && p.optString("highPrice").isNotBlank()) {
                                                    append("\nFaixa observada: ${p.optString("lowPrice")} a ${p.optString("highPrice")}")
                                                }
                                                if (p.optString("averagePrice").isNotBlank()) append("\nMédia observada: ${p.optString("averagePrice")}")
                                                if (p.optString("suggestedPrice").isNotBlank()) append("\nReferência sugerida: ${p.optString("suggestedPrice")}")
                                                append("\nConfiança informada: ${p.optString("confidence", "Baixa")}")
                                                if (p.optString("summary").isNotBlank()) append("\n${p.optString("summary")}")
                                                val marketplaceRows = p.optJSONArray("marketplaces")
                                                if (marketplaceRows != null) {
                                                    append("\n\nPREÇOS POR MARKETPLACE")
                                                    for (marketIndex in 0 until marketplaceRows.length()) {
                                                        val market = marketplaceRows.optJSONObject(marketIndex) ?: continue
                                                        append("\n${market.optString("platform")}: ")
                                                        val low = market.optString("lowPrice")
                                                        val average = market.optString("averagePrice")
                                                        val high = market.optString("highPrice")
                                                        if (average.isNotBlank()) {
                                                            append("média ${average}")
                                                            if (low.isNotBlank()) append(" • menor ${low}")
                                                            if (high.isNotBlank()) append(" • maior ${high}")
                                                        } else append("sem preço confirmado")
                                                        append(" • ${market.optInt("comparableCount")} oferta(s)")
                                                        if (market.optString("summary").isNotBlank()) append("\n${market.optString("summary")}")
                                                    }
                                                }
                                            }
                                        } ?: "Pesquisa de preços indisponível."
                                        val bodyText = buildString {
                                            if (generated.optString("subtitle").isNotBlank()) append(generated.optString("subtitle") + "\n\n")
                                            append(generated.optString("body"))
                                            val benefits = generated.optJSONArray("benefits")
                                            if (benefits != null && benefits.length() > 0) {
                                                append("\n\nDESTAQUES")
                                                for (i in 0 until benefits.length()) append("\n• ${benefits.optString(i)}")
                                            }
                                            if (generated.optString("cta").isNotBlank()) append("\n\nCHAMADA PARA AÇÃO\n${generated.optString("cta")}")
                                            if (generated.optString("caption").isNotBlank()) append("\n\nLEGENDA\n${generated.optString("caption")}")
                                        }
                                        val ad = Ad(
                                            generated.optString("title"), bodyText, generated.optString("tags"),
                                            selectedChannel,
                                            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")).format(Date()),
                                            researchText, sources
                                        )
                                        latest = ad
                                        history = listOf(ad) + history
                                        saveAds(ctx, history)
                                        try {
                                            withContext(Dispatchers.IO) {
                                                val photoPath = selectedPhoto?.let {
                                                    SupabaseRepository.uploadPhoto(ctx, Uri.parse(it), ctx.contentResolver)
                                                }
                                                SupabaseRepository.saveAd(
                                                    ctx, selectedProduct, ad.title, ad.body, ad.tags,
                                                    selectedChannel, photoPath
                                                )
                                            }
                                            savingMessage = "Anúncio gerado e salvo na sua conta."
                                        } catch (_: Exception) {
                                            savingMessage = "Anúncio gerado! A cópia ficou salva neste aparelho; a sincronização falhou."
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, e.message ?: "Não foi possível gerar o anúncio.", Toast.LENGTH_LONG).show()
                                    } finally {
                                        generating = false
                                    }
                                }
                            },
                            enabled = product.isNotBlank() && !generating,
                            modifier = Modifier.fillMaxWidth().height(58.dp),
                            shape = RoundedCornerShape(17.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Violet),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp)
                        ) {
                            if (generating) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("CRIANDO SEU ANÚNCIO...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, null)
                                Spacer(Modifier.width(9.dp))
                                Text("GERAR ANÚNCIO COM IA", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                    item { savingMessage?.let { StatusLine(it) } }
                    item {
                        latest?.let { ad -> SeparateResultCards(ad, onCopy = copyText) }
                    }
                    item {
                        Text(
                            "Feito para criar anúncios mais claros, atraentes e prontos para adaptar ao seu público.",
                            color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        )
                    }
                }

                1 -> Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                    BrandHeader("BIBLIOTECA DE ANÚNCIOS")
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Sua biblioteca", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${history.size} anúncio(s) salvo(s)", color = Muted, fontSize = 12.sp)
                        }
                        if (history.isNotEmpty()) {
                            TextButton(onClick = {
                                history = emptyList()
                                saveAds(ctx, history)
                            }) { Text("Limpar deste aparelho", color = Color(0xFFB42318)) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (history.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(74.dp).clip(CircleShape).background(SoftViolet), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.AutoAwesome, null, tint = Violet, modifier = Modifier.size(34.dp))
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("Sua próxima ideia começa aqui", color = Ink, fontWeight = FontWeight.Bold)
                                Text("Os anúncios criados vão aparecer nesta biblioteca.", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(14.dp))
                                OutlinedButton(onClick = { tab = 0 }) { Text("Criar meu primeiro anúncio") }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(history) { ad ->
                                HistoryCard(ad, onCopy = { copyText("${ad.title}\n\n${ad.body}\n\n${ad.tags}") })
                            }
                        }
                    }
                }

                2 -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    BrandHeader("PLANOS E RECURSOS")
                    Spacer(Modifier.height(20.dp))
                    Text("Escolha seu próximo nível.", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Comece sem pagar e evolua conforme suas campanhas crescem.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 17.dp))
                    CurrentPlanCard(currentPlanCode, currentPlanEnd)
                    PlanCard("Free", "Grátis", "3 anúncios/mês", "0 vídeos/mês", listOf("Criação de anúncios", "Histórico sincronizado", "Pesquisa de preços quando disponível"), false, current = currentPlanCode == "free")
                    PlanCard("Pro", "R$ 29,90", "100 anúncios/mês", "5 vídeos/mês", listOf("Mais volume de criação", "Para quem anuncia com frequência"), false, current = currentPlanCode == "pro")
                    PlanCard("Business", "R$ 49,90", "300 anúncios/mês", "12 vídeos/mês", listOf("Para várias campanhas", "Maior capacidade mensal"), false, current = currentPlanCode == "business")
                    PlanCard("Premium", "R$ 79,90", "600 anúncios/mês", "20 vídeos/mês", listOf("Maior limite disponível", "Para operação intensa"), true, current = currentPlanCode == "premium")
                    Spacer(Modifier.height(8.dp))
                    Surface(color = Color(0xFFFFF4E5), shape = RoundedCornerShape(15.dp)) {
                        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Info, null, tint = Color(0xFF9A6415))
                            Spacer(Modifier.width(9.dp))
                            Text(
                                "Os preços e limites são os cadastrados no banco. A cobrança e ativação automática dos planos pagos ainda dependem da integração e validação do Google Play Billing. Os créditos de vídeo também dependem de um serviço de geração de vídeo.",
                                color = Color(0xFF79521C), fontSize = 11.sp, lineHeight = 16.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
                3 -> SettingsScreen(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    onOpenPlans = { tab = 2 },
                    onSwitchAccount = { SupabaseRepository.signOut(ctx); signedIn = false; tab = 0 },
                    onSignedOut = { SupabaseRepository.signOut(ctx); signedIn = false; tab = 0 }
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenPlans: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var newEmail by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { SupabaseRepository.loadAccount(context) } }
            .onSuccess { user ->
                displayName = user.optJSONObject("user_metadata")?.optString("display_name").orEmpty()
                email = user.optString("email"); newEmail = email
            }.onFailure { message = it.message ?: "Não foi possível carregar a conta." }
        loading = false
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        BrandHeader("CENTRAL DA CONTA")
        Text("Configurações", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
        Text("Gerencie seu perfil, acesso e segurança.", color = Muted, fontSize = 13.sp)
        SettingsPanel("CONTA", Icons.Rounded.Person) {
            Text("Nome de exibição", color = Muted, fontSize = 11.sp)
            OutlinedTextField(displayName, { displayName = it.take(60) }, Modifier.fillMaxWidth(), placeholder = { Text("Seu nome") }, singleLine = true, shape = RoundedCornerShape(13.dp), colors = fieldColors())
            Text("E-mail atual", color = Muted, fontSize = 11.sp)
            OutlinedTextField(email, {}, Modifier.fillMaxWidth(), enabled = false, singleLine = true, shape = RoundedCornerShape(13.dp), colors = fieldColors())
            Text("Novo e-mail de login", color = Muted, fontSize = 11.sp)
            OutlinedTextField(newEmail, { newEmail = it.take(160) }, Modifier.fillMaxWidth(), placeholder = { Text("novo@email.com") }, singleLine = true, shape = RoundedCornerShape(13.dp), colors = fieldColors())
            Button(onClick = {
                if (newEmail.isNotBlank() && !newEmail.contains("@")) { message = "Informe um e-mail válido."; return@Button }
                saving = true; message = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SupabaseRepository.updateAccount(context, displayName.trim(), newEmail.trim()) }
                        message = if (newEmail.trim() != email) "Nome atualizado. Confirme a alteração do e-mail pelos links enviados pelo Supabase." else "Nome da conta atualizado."
                        email = newEmail.trim()
                    } catch (ex: Exception) { message = ex.message ?: "Não foi possível atualizar a conta." }
                    finally { saving = false }
                }
            }, enabled = !saving && !loading, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Text("SALVAR ALTERAÇÕES", fontWeight = FontWeight.Bold)
            }
        }
        SettingsPanel("SEGURANÇA", Icons.Rounded.Shield) {
            Text("A sessão é protegida com criptografia AES-GCM pelo Android Keystore. Nunca compartilhe sua senha ou códigos de confirmação.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            Text("A mudança de e-mail pode exigir confirmação no endereço atual e no novo, conforme as regras do Supabase.", color = Muted, fontSize = 11.sp)
        }
        SettingsPanel("PLANOS", Icons.Rounded.WorkspacePremium) {
            Text("Consulte os limites e escolha o plano adequado para suas campanhas.", color = Muted, fontSize = 12.sp)
            OutlinedButton(onClick = onOpenPlans, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                Icon(Icons.Rounded.Tune, null); Spacer(Modifier.width(8.dp)); Text("VER PLANOS E ALTERAR PLANO")
            }
        }
        SettingsPanel("SESSÃO", Icons.Rounded.ManageAccounts) {
            Text("Você pode encerrar esta sessão ou entrar com outra conta neste aparelho.", color = Muted, fontSize = 12.sp)
            OutlinedButton(onClick = onSwitchAccount, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) { Icon(Icons.Rounded.SwitchAccount, null); Spacer(Modifier.width(8.dp)); Text("ENTRAR COM OUTRA CONTA") }
            Button(onClick = onSignedOut, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9B345C))) { Icon(Icons.Rounded.Logout, null); Spacer(Modifier.width(8.dp)); Text("SAIR DA CONTA") }
        }
        message?.let { Text(it, color = if (it.contains("atualizado", true) || it.contains("Confirme", true)) Mint else Color(0xFFFF9EAD), fontSize = 12.sp) }
        if (loading) CircularProgressIndicator(color = Violet, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun SettingsPanel(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color(0xFF211532), shape = RoundedCornerShape(20.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = Violet); Spacer(Modifier.width(9.dp)); Text(title, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .8.sp) }
            content()
        }
    }
}

@Composable
private fun HeroBanner() {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
            .background(Brush.linearGradient(listOf(PurpleDeep, Violet, Pink)))
            .padding(20.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color.White.copy(alpha = .18f), shape = CircleShape) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("ADGENIUS AI", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Rounded.Bolt, null, tint = Amber, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(17.dp))
            Text("Ideias que viram\nanúncios melhores.", color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold)
            Text("Sua central inteligente de criação e pesquisa.", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
            Spacer(Modifier.height(15.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HeroPill(Icons.Rounded.EditNote, "Texto com IA")
                HeroPill(Icons.Rounded.TravelExplore, "Pesquisa")
                HeroPill(Icons.Rounded.PhotoCamera, "Imagem")
            }
        }
    }
}

@Composable
private fun HeroPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Surface(color = Color.White.copy(alpha = .16f), shape = RoundedCornerShape(50)) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}


@Composable
private fun SeparateResultCards(ad: Ad, onCopy: (String) -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Text("SEU CONTEÚDO PRONTO", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        OutputSection("TÍTULO DO ANÚNCIO", ad.title, onCopy)
        OutputSection("DESCRIÇÃO DO PRODUTO", ad.body, onCopy)
        OutputSection("HASHTAGS", ad.tags, onCopy)
        if (ad.priceResearch.isNotBlank()) {
            OutputSection("PESQUISA DE PREÇOS", ad.priceResearch, onCopy)
            ad.sources.forEach { source ->
                Text("↗ ${source.title}", color = Violet, fontSize = 11.sp,
                    modifier = Modifier.clickable { runCatching { uriHandler.openUri(source.url) } }.padding(start = 4.dp))
            }
        }
        OutlinedButton(onClick = {
            val text = "${ad.title}\n\n${ad.body}\n\n${ad.tags}"
            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
            runCatching { context.startActivity(Intent.createChooser(send, "Compartilhar anúncio")) }
        }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(8.dp)); Text("COMPARTILHAR CONTEÚDO")
        }
        Text("Copie cada bloco separadamente. Confira preço, frete e disponibilidade antes de publicar.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun OutputSection(title: String, value: String, onCopy: (String) -> Unit) {
    Surface(color = Color(0xFF211532), shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Violet, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .8.sp)
            Text(value, color = Ink, fontSize = 13.sp, lineHeight = 20.sp)
            OutlinedButton(onClick = { onCopy(value) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp)); Text("COPIAR")
            }
        }
    }
}

@Composable
private fun ResultCard(ad: Ad, onCopy: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF211532))
            .border(1.dp, Line, RoundedCornerShape(22.dp)).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(color = SoftMint, shape = RoundedCornerShape(50)) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("ANÚNCIO GERADO", color = Color(0xFF267A65), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(ad.channel, color = Violet, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text(ad.title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 25.sp, modifier = Modifier.padding(top = 14.dp))
        Text(ad.body, color = Color(0xFF45435A), fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
        if (ad.tags.isNotBlank()) {
            Surface(color = SoftViolet, shape = RoundedCornerShape(13.dp), modifier = Modifier.padding(top = 12.dp)) {
                Text(ad.tags, color = PurpleDeep, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(11.dp))
            }
        }
        if (ad.priceResearch.isNotBlank()) {
            HorizontalDivider(color = Line, modifier = Modifier.padding(vertical = 14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.QueryStats, null, tint = Mint)
                Spacer(Modifier.width(7.dp))
                Text("PESQUISA DE PREÇOS", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .6.sp)
            }
            Text(ad.priceResearch, color = Muted, fontSize = 11.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
            val uriHandler = LocalUriHandler.current
            ad.sources.forEach { source ->
                Text(
                    "↗ ${source.title}", color = Violet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { runCatching { uriHandler.openUri(source.url) } }.padding(top = 7.dp)
                )
            }
            Text("Confira os valores na loja antes de anunciar; preços e estoque podem mudar.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        }
        Button(
            onClick = onCopy, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(48.dp),
            shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Ink)
        ) {
            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("COPIAR ANÚNCIO COMPLETO", fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}

@Composable
private fun HistoryCard(ad: Ad, onCopy: () -> Unit) {
    Surface(color = Color(0xFF211532), shape = RoundedCornerShape(18.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Line)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = SoftViolet, shape = RoundedCornerShape(7.dp)) {
                    Text(ad.channel, color = Violet, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(ad.date, color = Muted, fontSize = 10.sp)
            }
            Text(ad.title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(top = 9.dp))
            Text(ad.body, color = Muted, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 3, modifier = Modifier.padding(top = 5.dp))
            TextButton(onClick = onCopy, contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text("Copiar texto")
            }
        }
    }
}

@Composable
private fun CurrentPlanCard(planCode: String, periodEnd: String) {
    val planName = when (planCode.lowercase()) {
        "pro" -> "Pro"
        "business" -> "Business"
        "premium" -> "Premium"
        else -> "Free"
    }
    Surface(
        color = SoftMint,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFEBDD)),
        modifier = Modifier.fillMaxWidth().padding(bottom = 15.dp)
    ) {
        Row(
            Modifier.padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF211532)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Verified, null, tint = Mint, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("SEU PLANO ATUAL", color = Color(0xFF267A65), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
                Text(planName, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (periodEnd.length >= 10) "Ativo até ${periodEnd.take(10)}" else "Plano ativo na sua conta",
                    color = Color(0xFF4F766B), fontSize = 10.sp
                )
            }
            Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun PlanCard(name: String, price: String, ads: String, videos: String, features: List<String>, featured: Boolean, current: Boolean = false) {
    val background = if (featured) Color(0xFF32145F) else Color(0xFF211532)
    val foreground = if (featured) Color.White else Ink
    Surface(
        color = background, shape = RoundedCornerShape(20.dp),
        border = if (featured) null else androidx.compose.foundation.BorderStroke(1.dp, Line),
        tonalElevation = if (featured) 4.dp else 0.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, color = foreground, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Spacer(Modifier.weight(1f))
                if (current) Surface(color = Mint, shape = RoundedCornerShape(50)) {
                    Text("SEU PLANO", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                } else if (featured) Surface(color = Violet, shape = RoundedCornerShape(50)) {
                    Text("MAIS COMPLETO", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                }
            }
            Text(price, color = if (featured) Color(0xFFD9D0FF) else Violet, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp, modifier = Modifier.padding(top = 5.dp))
            Text("$ads  •  $videos", color = if (featured) Color.White.copy(alpha = .8f) else Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            features.forEach {
                Row(Modifier.padding(top = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = if (featured) Mint else Violet, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(it, color = if (featured) Color.White.copy(alpha = .85f) else Muted, fontSize = 11.sp)
                }
            }
            Text(
                when {
                    current -> "ATIVO NA SUA CONTA"
                    name == "Free" -> "PLANO DISPONÍVEL"
                    else -> "ATIVAÇÃO PAGA EM INTEGRAÇÃO"
                },
                color = if (featured) Color(0xFFD9D0FF) else Muted, fontSize = 9.sp,
                fontWeight = FontWeight.Bold, letterSpacing = .5.sp, modifier = Modifier.padding(top = 13.dp)
            )
        }
    }
    Spacer(Modifier.height(11.dp))
}

@Composable
private fun ChoiceChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { option ->
            val active = option == selected
            Surface(
                modifier = Modifier.weight(1f).clickable { onSelect(option) },
                color = if (active) Violet else Color.White,
                shape = RoundedCornerShape(12.dp),
                border = if (active) null else androidx.compose.foundation.BorderStroke(1.dp, Line)
            ) {
                Text(
                    option, color = if (active) Color.White else Muted,
                    fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 3.dp, vertical = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column {
        Text(title, color = Ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun BrandHeader(subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(43.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(PurpleDeep, Pink))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(23.dp)) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text("AdGenius AI", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = Muted, fontSize = 8.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FieldLabel(label: String, hint: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
        if (hint.isNotBlank()) {
            Spacer(Modifier.width(7.dp))
            Text("• $hint", color = Muted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun StatusLine(message: String) {
    Surface(color = SoftMint, shape = RoundedCornerShape(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = Mint, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text(message, color = Color(0xFF276A5B), fontSize = 11.sp)
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Violet, unfocusedBorderColor = Line, focusedLabelColor = Violet, cursorColor = Violet,
    focusedTextColor = Ink, unfocusedTextColor = Ink, focusedPlaceholderColor = Muted, unfocusedPlaceholderColor = Muted,
    focusedContainerColor = Color(0xFF211532), unfocusedContainerColor = Color(0xFF211532),
    disabledTextColor = Muted, disabledContainerColor = Color(0xFF211532)
)

@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState())
            .padding(23.dp), verticalArrangement = Arrangement.Center
    ) {
        HeroBanner()
        Spacer(Modifier.height(25.dp))
        Text(if (creating) "Crie sua conta" else "Que bom ter você de volta!", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("Entre para criar e manter seus anúncios sincronizados.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        OutlinedTextField(
            email, { email = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("E-mail") }, placeholder = { Text("voce@email.com") },
            leadingIcon = { Icon(Icons.Rounded.Email, null, tint = Violet) },
            singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors()
        )
        Spacer(Modifier.height(11.dp))
        OutlinedTextField(
            password, { password = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Senha") }, leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = Violet) },
            singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            shape = RoundedCornerShape(14.dp), colors = fieldColors()
        )
        error?.let {
            Text(it, color = Color(0xFFB42318), fontSize = 12.sp, modifier = Modifier.padding(top = 9.dp))
        }
        Button(
            onClick = {
                if (!email.contains("@") || password.length < 6) {
                    error = "Informe um e-mail válido e uma senha com pelo menos 6 caracteres."
                    return@Button
                }
                loading = true
                error = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            if (creating) SupabaseRepository.signUp(ctx, email.trim(), password)
                            else SupabaseRepository.signIn(ctx, email.trim(), password)
                        }
                        onAuthenticated()
                    } catch (e: Exception) {
                        error = e.message ?: "Não foi possível acessar a conta."
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading, modifier = Modifier.fillMaxWidth().padding(top = 15.dp).height(54.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(19.dp), color = Color.White, strokeWidth = 2.dp)
            else Text(if (creating) "CRIAR CONTA" else "ENTRAR NA MINHA CONTA", fontWeight = FontWeight.ExtraBold)
        }
        TextButton(onClick = { creating = !creating; error = null }, modifier = Modifier.fillMaxWidth()) {
            Text(if (creating) "Já tenho uma conta. Entrar" else "Ainda não tenho conta. Criar cadastro")
        }
        Text(
            "A confirmação do e-mail pode ser solicitada antes do primeiro acesso.",
            color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )
    }
}

private fun loadAds(ctx: Context): List<Ad> = try {
    val array = JSONArray(ctx.getSharedPreferences("adgenius", 0).getString("ads", "[]") ?: "[]")
    (0 until array.length()).map { i ->
        val item = array.getJSONObject(i)
        val sources = mutableListOf<PriceSource>()
        val sourceArray = item.optJSONArray("sources")
        if (sourceArray != null) for (j in 0 until sourceArray.length()) {
            val source = sourceArray.optJSONObject(j) ?: continue
            sources.add(PriceSource(source.optString("title"), source.optString("url")))
        }
        Ad(
            item.optString("title"), item.optString("body"), item.optString("tags"),
            item.optString("channel"), item.optString("date"),
            item.optString("priceResearch"), sources
        )
    }
} catch (_: Exception) {
    emptyList()
}

private fun saveAds(ctx: Context, ads: List<Ad>) {
    val array = JSONArray()
    ads.take(100).forEach { ad ->
        array.put(JSONObject().apply {
            put("title", ad.title)
            put("body", ad.body)
            put("tags", ad.tags)
            put("channel", ad.channel)
            put("date", ad.date)
            put("priceResearch", ad.priceResearch)
            put("sources", JSONArray().apply {
                ad.sources.forEach { source ->
                    put(JSONObject().put("title", source.title).put("url", source.url))
                }
            })
        })
    }
    ctx.getSharedPreferences("adgenius", 0).edit().putString("ads", array.toString()).apply()
}

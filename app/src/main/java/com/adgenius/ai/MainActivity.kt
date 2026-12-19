package com.adgenius.ai

import android.content.Context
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF11182B)
private val Violet = Color(0xFF7161E8)
private val Mint = Color(0xFF24B995)
private val Muted = Color(0xFF788198)
private val Canvas = Color(0xFFF5F6FA)
private val Line = Color(0xFFE5E8F0)
private data class Ad(val title:String,val body:String,val tags:String,val channel:String,val date:String,val priceResearch:String = "")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App() }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var details by rememberSaveable { mutableStateOf("") }
    var channel by rememberSaveable { mutableStateOf("Instagram") }
    var tone by rememberSaveable { mutableStateOf("Persuasivo") }
    var plan by rememberSaveable { mutableStateOf(ctx.getSharedPreferences("adgenius",0).getString("plan","Free") ?: "Free") }
    var history by remember { mutableStateOf(loadAds(ctx)) }
    var signedIn by remember { mutableStateOf(SupabaseRepository.currentUserId(ctx) != null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(signedIn) {
        if (signedIn) {
            try {
                val remote = withContext(Dispatchers.IO) { SupabaseRepository.loadAds(ctx) }
                history = (0 until remote.length()).map { i ->
                    val o = remote.getJSONObject(i)
                    Ad(o.optString("title"), o.optString("body"), o.optString("tags"), o.optString("channel"), o.optString("created_at").take(16).replace("T", " "))
                }
                saveAds(ctx, history)
            } catch (e: Exception) {
                Toast.makeText(ctx, "Não foi possível sincronizar: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }
    if (!signedIn) {
        AuthScreen(onAuthenticated = { signedIn = true })
        return
    }
    var latest by remember { mutableStateOf<Ad?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo = it?.toString() }
    fun copy(s:String) { clipboard.setText(AnnotatedString(s)); Toast.makeText(ctx,"Texto copiado!",Toast.LENGTH_SHORT).show() }

    MaterialTheme(colorScheme = lightColorScheme(primary=Violet,secondary=Mint,background=Canvas,surface=Color.White)) {
        Scaffold(containerColor=Canvas,bottomBar={
            NavigationBar(containerColor=Color.White) {
                NavigationBarItem(tab==0,{tab=0},icon={Icon(Icons.Rounded.AutoAwesome,null)},label={Text("Criar")})
                NavigationBarItem(tab==1,{tab=1},icon={Icon(Icons.Rounded.FolderOpen,null)},label={Text("Anúncios")})
                NavigationBarItem(tab==2,{tab=2},icon={Icon(Icons.Rounded.WorkspacePremium,null)},label={Text("Planos")})
            }
        }) { pad ->
            when(tab) {
                0 -> Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Header("Estúdio de anúncios") }
                        TextButton(onClick={ SupabaseRepository.signOut(ctx); signedIn=false }) { Text("Sair") }
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("Seu próximo anúncio começa aqui.",fontSize=27.sp,fontWeight=FontWeight.ExtraBold,color=Ink)
                    Text("Crie textos de venda para seus canais.",color=Muted,fontSize=13.sp,modifier=Modifier.padding(top=5.dp,bottom=20.dp))
                    Label("FOTO DO PRODUTO")
                    Box(Modifier.fillMaxWidth().height(175.dp).padding(top=8.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp,Line,RoundedCornerShape(18.dp)).clickable { picker.launch("image/*") },contentAlignment=Alignment.Center) {
                        if(photo!=null) {
                            AsyncImage(Uri.parse(photo),"Foto do produto",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                            Text("Remover foto",Modifier.align(Alignment.BottomEnd).padding(10.dp).background(Ink,RoundedCornerShape(20.dp)).clickable { photo=null }.padding(9.dp),color=Color.White,fontSize=11.sp)
                        } else Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.AddPhotoAlternate,null,tint=Violet,modifier=Modifier.size(34.dp))
                            Text("Toque para adicionar uma foto",fontWeight=FontWeight.Bold,color=Ink)
                            Text("JPG, PNG ou WEBP",fontSize=11.sp,color=Muted)
                        }
                    }
                    Spacer(Modifier.height(17.dp))
                    Label("NOME DO PRODUTO")
                    OutlinedTextField(name,{name=it},Modifier.fillMaxWidth().padding(top=6.dp),placeholder={Text("Ex.: Tênis esportivo")},singleLine=true,shape=RoundedCornerShape(12.dp))
                    Spacer(Modifier.height(15.dp))
                    Label("CANAL")
                    Row(Modifier.padding(top=7.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        listOf("Instagram","Facebook","TikTok","Shopee").forEach { p ->
                            val active=channel==p
                            Surface(Modifier.weight(1f).clickable { channel=p },color=if(active) Ink else Color.White,shape=RoundedCornerShape(10.dp),border=if(active)null else androidx.compose.foundation.BorderStroke(1.dp,Line)) {
                                Text(p,Modifier.padding(vertical=12.dp),textAlign=TextAlign.Center,color=if(active)Color.White else Muted,fontSize=9.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(15.dp))
                    Label("DETALHES EXTRAS")
                    OutlinedTextField(details,{details=it},Modifier.fillMaxWidth().padding(top=6.dp),placeholder={Text("Preço, cor, tamanho, benefícios...")},minLines=3,shape=RoundedCornerShape(12.dp))
                    Spacer(Modifier.height(15.dp))
                    Label("ESTILO DO ANÚNCIO")
                    Row(Modifier.fillMaxWidth().padding(top=7.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        listOf("Persuasivo","Elegante","Descontraído","Urgência").forEach { style ->
                            val active = tone == style
                            Surface(Modifier.weight(1f).clickable { tone = style },color=if(active)Violet else Color.White,shape=RoundedCornerShape(10.dp),border=if(active)null else androidx.compose.foundation.BorderStroke(1.dp,Line)) {
                                Text(style,Modifier.padding(vertical=11.dp),textAlign=TextAlign.Center,color=if(active)Color.White else Muted,fontSize=9.sp)
                            }
                        }
                    }
                    Text("A IA pesquisa preços atuais de produtos semelhantes na internet.",fontSize=10.sp,color=Muted,modifier=Modifier.padding(top=7.dp))
                    Button(onClick={
                        if (isGenerating) return@Button
                        isGenerating = true
                        val product = name.trim().ifBlank { "Nosso produto" }
                        val productDetails = details.trim()
                        val selectedChannel = channel
                        val selectedTone = tone
                        val selectedPhoto = photo
                        scope.launch {
                            try {
                                val generated = withContext(Dispatchers.IO) {
                                    SupabaseRepository.generateAd(
                                        ctx,
                                        product,
                                        productDetails,
                                        selectedChannel,
                                        selectedTone,
                                        selectedPhoto?.let { Uri.parse(it) },
                                        ctx.contentResolver
                                    )
                                }
                                val ad = Ad(
                                    generated.optString("title"),
                                    buildString {
                                        if (generated.optString("subtitle").isNotBlank()) append(generated.optString("subtitle") + "\n\n")
                                        append(generated.optString("body"))
                                        val benefits = generated.optJSONArray("benefits")
                                        if (benefits != null && benefits.length() > 0) {
                                            append("\n\nDESTAQUES")
                                            for (i in 0 until benefits.length()) append("\n• " + benefits.optString(i))
                                        }
                                        if (generated.optString("cta").isNotBlank()) append("\n\nCHAMADA PARA AÇÃO\n" + generated.optString("cta"))
                                        if (generated.optString("caption").isNotBlank()) append("\n\nLEGENDA\n" + generated.optString("caption"))
                                    },
                                    generated.optString("tags"),
                                    selectedChannel,
                                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt","BR")).format(Date()),
                                    generated.optJSONObject("priceResearch")?.let { p ->
                                        buildString {
                                            append("PESQUISA DE PREÇOS\n")
                                            if (p.optBoolean("found")) {
                                                if (p.optString("lowPrice").isNotBlank() || p.optString("highPrice").isNotBlank()) append("Faixa encontrada: ${p.optString("lowPrice")} – ${p.optString("highPrice")}\n")
                                                if (p.optString("averagePrice").isNotBlank()) append("Média observada: ${p.optString("averagePrice")}\n")
                                                if (p.optString("suggestedPrice").isNotBlank()) append("Preço sugerido: ${p.optString("suggestedPrice")}\n")
                                                append("Confiança: ${p.optString("confidence")}\n")
                                            } else append("Não foram encontrados preços comparáveis confiáveis.\n")
                                            append(p.optString("summary"))
                                            val queries = generated.optJSONArray("searchQueries")
                                            if (queries != null && queries.length() > 0) {
                                                append("\nPesquisas realizadas:")
                                                for (q in 0 until queries.length()) append("\n• ${queries.optString(q)}")
                                            }
                                            val sources = p.optJSONArray("sources")
                                            if (sources != null) for (i in 0 until sources.length()) {
                                                val s = sources.optJSONObject(i) ?: continue
                                                append("\nFonte: ${s.optString("title")} ${s.optString("url")}")
                                            }
                                        }
                                    } ?: "Pesquisa de preços indisponível."
                                )
                                latest = ad
                                history = listOf(ad) + history
                                saveAds(ctx, history)

                                withContext(Dispatchers.IO) {
                                    val photoPath = selectedPhoto?.let {
                                        SupabaseRepository.uploadPhoto(ctx, Uri.parse(it), ctx.contentResolver)
                                    }
                                    SupabaseRepository.saveAd(
                                        ctx, product, ad.title, ad.body, ad.tags, selectedChannel, photoPath
                                    )
                                }
                                val remote = withContext(Dispatchers.IO) { SupabaseRepository.loadAds(ctx) }
                                history = (0 until remote.length()).map { i ->
                                    val o = remote.getJSONObject(i)
                                    Ad(
                                        o.optString("title"), o.optString("body"), o.optString("tags"),
                                        o.optString("channel"),
                                        o.optString("created_at").take(16).replace("T", " ")
                                    )
                                }
                                saveAds(ctx, history)
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "Não foi possível gerar/salvar: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isGenerating = false
                            }
                        }
                    },enabled=(name.isNotBlank()||details.isNotBlank()) && !isGenerating,modifier=Modifier.fillMaxWidth().padding(top=16.dp).height(52.dp),shape=RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.AutoAwesome,null); Spacer(Modifier.width(8.dp)); Text(if(isGenerating) "GERANDO..." else "GERAR MEU ANÚNCIO",fontWeight=FontWeight.Bold)
                    }
                    Text("Anúncios criados com IA Gemini. A foto do produto pode ser analisada para deixar o texto mais específico.",fontSize=10.sp,color=Muted,modifier=Modifier.padding(top=8.dp))
                    latest?.let { ad ->
                        Card(Modifier.padding(top=18.dp),colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(16.dp)) {
                            Column(Modifier.padding(15.dp)) {
                                Text("Anúncio criado",color=Mint,fontWeight=FontWeight.Bold)
                                Text(ad.title,color=Ink,fontWeight=FontWeight.Bold,fontSize=17.sp,modifier=Modifier.padding(top=8.dp))
                                Text(ad.body,color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=6.dp))
                                if(ad.priceResearch.isNotBlank()) Text(ad.priceResearch,color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=12.dp))
                                Text(ad.tags,color=Violet,fontSize=11.sp,modifier=Modifier.padding(top=7.dp))
                                OutlinedButton({copy(ad.title+"\n\n"+ad.body+"\n\n"+ad.tags)},Modifier.fillMaxWidth().padding(top=8.dp)){Text("COPIAR ANÚNCIO")}
                            }
                        }
                    }
                }
                1 -> Column(Modifier.fillMaxSize().padding(pad).padding(20.dp)) {
                    Header("Seus anúncios salvos")
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Meu histórico",fontSize=24.sp,fontWeight=FontWeight.ExtraBold,color=Ink)
                            Text(history.size.toString()+" anúncio(s) salvo(s)",fontSize=12.sp,color=Muted)
                        }
                        if(history.isNotEmpty()) TextButton(onClick={history=emptyList();saveAds(ctx,history)}){Text("Limpar")}
                    }
                    if(history.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.FolderOpen,null,tint=Muted,modifier=Modifier.size(45.dp))
                            Text("Ainda não há anúncios",fontWeight=FontWeight.Bold,color=Ink)
                            Text("Os anúncios criados aparecerão aqui.",fontSize=12.sp,color=Muted)
                        }
                    } else LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)) {
                        items(history) { ad ->
                            Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(15.dp)) {
                                Column(Modifier.padding(14.dp)) {
                                    Row { Text(ad.channel,color=Violet,fontSize=10.sp,fontWeight=FontWeight.Bold); Spacer(Modifier.weight(1f)); Text(ad.date,color=Muted,fontSize=10.sp) }
                                    Text(ad.title,color=Ink,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=7.dp))
                                    Text(ad.body,color=Muted,fontSize=12.sp,maxLines=3,modifier=Modifier.padding(top=5.dp))
                                    TextButton(onClick={copy(ad.title+"\n\n"+ad.body+"\n\n"+ad.tags)}){Text("Copiar anúncio")}
                                }
                            }
                        }
                    }
                }
                else -> Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Header("Planos e benefícios")
                    Spacer(Modifier.height(22.dp))
                    Text("Escolha seu ritmo.",fontSize=27.sp,fontWeight=FontWeight.ExtraBold,color=Ink)
                    Text("Comece grátis e aumente seus limites quando precisar.",fontSize=12.sp,color=Muted,modifier=Modifier.padding(top=6.dp,bottom=16.dp))
                    val tiers=listOf(
                        Triple("Free","Grátis","3 anúncios/mês • 0 vídeos"),
                        Triple("Pro","R$ 29,90/mês","100 anúncios/mês • 5 vídeos/mês"),
                        Triple("Business","R$ 49,90/mês","300 anúncios/mês • 12 vídeos/mês"),
                        Triple("Premium","R$ 79,90/mês","600 anúncios/mês • 20 vídeos/mês")
                    )
                    tiers.forEachIndexed { index,t ->
                        val dark = index == 3
                        Card(colors=CardDefaults.cardColors(containerColor=if(dark)Color(0xFF171D35) else Color.White),shape=RoundedCornerShape(17.dp)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(t.first,color=if(dark)Color.White else Ink,fontSize=19.sp,fontWeight=FontWeight.ExtraBold)
                                Text(t.second,color=if(dark)Color.White else Violet,fontSize=22.sp,fontWeight=FontWeight.ExtraBold,modifier=Modifier.padding(top=4.dp))
                                Text(t.third,color=if(dark)Color(0xFFD9DEEC) else Muted,fontSize=11.sp,modifier=Modifier.padding(top=7.dp))
                                val features=when(index) {
                                    0 -> listOf("Criação básica de anúncios","Histórico sincronizado","4 canais de publicação")
                                    1 -> listOf("Modelos avançados","5 créditos de vídeo por mês")
                                    2 -> listOf("Mais campanhas","12 créditos de vídeo por mês","Histórico na nuvem")
                                    else -> listOf("Maior limite mensal","20 créditos de vídeo por mês","Todos os recursos disponíveis")
                                }
                                features.forEach { Text("✓  "+it,color=if(dark)Color(0xFFD9DEEC) else Muted,fontSize=11.sp,modifier=Modifier.padding(top=7.dp)) }
                                Button(
                                    onClick={
                                        if(index==0) {
                                            plan="Free"
                                            ctx.getSharedPreferences("adgenius",0).edit().putString("plan",plan).apply()
                                        }
                                    },
                                    enabled=index==0,
                                    modifier=Modifier.fillMaxWidth().padding(top=12.dp),
                                    shape=RoundedCornerShape(11.dp),
                                    colors=ButtonDefaults.buttonColors(containerColor=if(dark)Violet else Ink)
                                ) {
                                    Text(if(index==0) "PLANO GRATUITO" else "ASSINATURA EM BREVE",fontWeight=FontWeight.Bold,fontSize=10.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFFFF5E4)),shape=RoundedCornerShape(13.dp)) {
                        Text("Os planos pagos já estão cadastrados no backend, mas a cobrança ainda não está ativada. Não selecione um plano pago até integrar e validar o Google Play Billing. A geração de vídeos também depende de um provedor externo de vídeo e processamento seguro no servidor.",Modifier.padding(12.dp),color=Color(0xFF76551D),fontSize=10.sp,lineHeight=15.sp)
                    }
                }
            }
        }
    }
}


@Composable
private fun AuthScreen(onAuthenticated: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    MaterialTheme(colorScheme=lightColorScheme(primary=Violet,secondary=Mint,background=Canvas,surface=Color.White)) {
        Column(Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement=Arrangement.Center) {
            Header("Sua conta na nuvem")
            Spacer(Modifier.height(28.dp))
            Text(if (creating) "Crie sua conta" else "Entre no AdGenius", fontSize=27.sp, fontWeight=FontWeight.ExtraBold, color=Ink)
            Text("Seus anúncios ficam salvos e sincronizados com segurança.", color=Muted, fontSize=13.sp, modifier=Modifier.padding(top=6.dp,bottom=20.dp))
            OutlinedTextField(email,{email=it},Modifier.fillMaxWidth(),label={Text("E-mail")},singleLine=true,shape=RoundedCornerShape(12.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(password,{password=it},Modifier.fillMaxWidth(),label={Text("Senha")},singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),shape=RoundedCornerShape(12.dp))
            error?.let { Text(it,color=Color(0xFFB3261E),fontSize=12.sp,modifier=Modifier.padding(top=10.dp)) }
            Button(onClick={
                if(email.isBlank() || password.length < 6) { error="Informe um e-mail válido e senha com pelo menos 6 caracteres."; return@Button }
                loading=true; error=null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            if(creating) SupabaseRepository.signUp(ctx,email.trim(),password)
                            else SupabaseRepository.signIn(ctx,email.trim(),password)
                        }
                        onAuthenticated()
                    } catch(e:Exception) { error=e.message ?: "Não foi possível acessar a conta." }
                    finally { loading=false }
                }
            },enabled=!loading,modifier=Modifier.fillMaxWidth().padding(top=16.dp).height(52.dp),shape=RoundedCornerShape(13.dp)) {
                Text(if(loading) "AGUARDE..." else if(creating) "CRIAR CONTA" else "ENTRAR",fontWeight=FontWeight.Bold)
            }
            TextButton(onClick={creating=!creating;error=null},modifier=Modifier.fillMaxWidth()) {
                Text(if(creating) "Já tenho uma conta. Entrar" else "Ainda não tenho conta. Criar cadastro")
            }
            Text("A confirmação do e-mail pode ser solicitada pelo Supabase antes do primeiro acesso.",color=Muted,fontSize=11.sp,textAlign=TextAlign.Center,modifier=Modifier.padding(top=12.dp))
        }
    }
}

@Composable private fun Header(sub:String) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(Ink),contentAlignment=Alignment.Center){Icon(Icons.Rounded.AutoAwesome,null,tint=Mint)}
        Spacer(Modifier.width(10.dp))
        Column { Text("AdGenius AI",fontSize=21.sp,fontWeight=FontWeight.ExtraBold,color=Ink); Text(sub.uppercase(),fontSize=9.sp,letterSpacing=1.2.sp,color=Muted,fontWeight=FontWeight.Bold) }
    }
}
@Composable private fun Label(s:String){Text(s,fontSize=10.sp,letterSpacing=.9.sp,fontWeight=FontWeight.Bold,color=Muted)}

private fun loadAds(ctx:Context):List<Ad> = try {
    val a=JSONArray(ctx.getSharedPreferences("adgenius",0).getString("ads","[]") ?: "[]")
    (0 until a.length()).map { i -> val o=a.getJSONObject(i); Ad(o.optString("title"),o.optString("body"),o.optString("tags"),o.optString("channel"),o.optString("date")) }
} catch (_:Exception) { emptyList() }

private fun saveAds(ctx:Context,ads:List<Ad>) {
    val a=JSONArray()
    ads.take(100).forEach { ad -> a.put(JSONObject().apply { put("title",ad.title);put("body",ad.body);put("tags",ad.tags);put("channel",ad.channel);put("date",ad.date);put("priceResearch",ad.priceResearch) }) }
    ctx.getSharedPreferences("adgenius",0).edit().putString("ads",a.toString()).apply()
}


private fun consumeFreeQuota(ctx: Context): Boolean {
    val prefs = ctx.getSharedPreferences("adgenius", Context.MODE_PRIVATE)
    val month = SimpleDateFormat("yyyyMM", Locale.US).format(Date())
    val key = "free_ads_" + month
    val used = prefs.getInt(key, 0)
    if (used >= 3) return false
    prefs.edit().putInt(key, used + 1).apply()
    return true
}

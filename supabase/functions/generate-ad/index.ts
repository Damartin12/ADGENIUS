import { createClient } from "npm:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

function json(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: corsHeaders });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Método não permitido." }, 405);

  try {
    const authorization = req.headers.get("Authorization") ?? "";
    const token = authorization.replace(/^Bearer\s+/i, "");
    if (!token || token === authorization) return json({ error: "Faça login novamente." }, 401);

    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const keyMapRaw = Deno.env.get("SUPABASE_PUBLISHABLE_KEYS");
    const legacyAnon = Deno.env.get("SUPABASE_ANON_KEY");
    const publishableKey = keyMapRaw ? JSON.parse(keyMapRaw).default : legacyAnon;
    if (!supabaseUrl || !publishableKey) {
      return json({ error: "Configuração do Supabase incompleta." }, 500);
    }

    const supabase = createClient(supabaseUrl, publishableKey, {
      global: { headers: { Authorization: authorization } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await supabase.auth.getUser(token);
    if (authError || !authData.user) return json({ error: "Sessão inválida. Entre novamente." }, 401);

    const geminiKey = Deno.env.get("GEMINI_API_KEY");
    if (!geminiKey) return json({ error: "A IA ainda não foi configurada. Adicione GEMINI_API_KEY nos Secrets do Supabase." }, 503);

    const body = await req.json();
    const productName = String(body.productName ?? "").trim().slice(0, 120);
    const details = String(body.details ?? "").trim().slice(0, 2000);
    const channel = String(body.channel ?? "Instagram").trim().slice(0, 40);
    const imageBase64 = typeof body.imageBase64 === "string" ? body.imageBase64 : "";
    const mimeType = String(body.mimeType ?? "");

    if (!productName && !details && !imageBase64) {
      return json({ error: "Informe o nome, os detalhes ou uma foto do produto." }, 400);
    }
    if (imageBase64.length > 4_200_000) return json({ error: "A imagem enviada para a IA é muito grande. Use uma imagem de até 3 MB." }, 413);
    if (imageBase64 && !["image/jpeg", "image/png", "image/webp"].includes(mimeType)) {
      return json({ error: "Formato de imagem inválido. Use JPG, PNG ou WEBP." }, 400);
    }

    const { data: credit, error: creditError } = await supabase.rpc("consume_generation_credit", { p_kind: "ad" });
    if (creditError) {
      console.error("Quota RPC failed:", creditError.message);
      return json({ error: "Não foi possível verificar seu limite. Tente novamente." }, 500);
    }
    if (!credit?.allowed) {
      return json({
        error: `Limite mensal do plano ${credit?.plan ?? "Free"} atingido (${credit?.used ?? 0}/${credit?.limit ?? 0}).`,
        quota: credit,
      }, 429);
    }

    const prompt = [
      "Você é um redator publicitário brasileiro especializado em anúncios de e-commerce.",
      "Analise a imagem do produto, quando houver, e use somente características visíveis ou informadas pelo usuário. Nunca invente preço, marca, material, garantia, resultados, estoque ou benefícios não comprovados.",
      "Crie um anúncio persuasivo, natural e específico para o canal indicado. Escreva em português brasileiro.",
      "Retorne SOMENTE um JSON válido, sem markdown, com exatamente estas chaves: title (título curto e chamativo), body (texto de anúncio com chamada para ação), tags (5 a 8 hashtags relevantes).",
      `Produto: ${productName || "não informado"}`,
      `Detalhes fornecidos: ${details || "nenhum"}`,
      `Canal: ${channel}`,
    ].join("\n");

    const parts: Array<Record<string, unknown>> = [{ text: prompt }];
    if (imageBase64) parts.push({ inlineData: { mimeType, data: imageBase64 } });

    const geminiResponse = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
      {
        method: "POST",
        headers: { "Content-Type": "application/json", "x-goog-api-key": geminiKey },
        body: JSON.stringify({
          contents: [{ role: "user", parts }],
          generationConfig: { responseMimeType: "application/json", temperature: 0.7, maxOutputTokens: 900 },
        }),
        signal: AbortSignal.timeout(55_000),
      },
    );

    if (!geminiResponse.ok) {
      const errorText = await geminiResponse.text();
      console.error("Gemini API error:", geminiResponse.status, errorText.slice(0, 500));
      return json({ error: geminiResponse.status === 429
        ? "A cota gratuita da IA foi atingida. Aguarde um pouco e tente novamente."
        : "A IA não conseguiu gerar o anúncio agora. Tente novamente." }, 502);
    }

    const result = await geminiResponse.json();
    const generatedText = result?.candidates?.[0]?.content?.parts
      ?.map((part: { text?: string }) => part.text ?? "").join("").trim();
    if (!generatedText) return json({ error: "A IA retornou uma resposta vazia. Tente novamente." }, 502);

    const ad = JSON.parse(generatedText);
    const title = String(ad.title ?? "").trim().slice(0, 160);
    const text = String(ad.body ?? "").trim().slice(0, 3000);
    const tags = String(ad.tags ?? "").trim().slice(0, 500);
    if (!title || !text || !tags) return json({ error: "A IA retornou um anúncio incompleto. Tente novamente." }, 502);

    return json({ title, body: text, tags, quota: credit });
  } catch (error) {
    console.error("generate-ad error:", error instanceof Error ? error.message : "unknown");
    return json({ error: "Ocorreu um erro ao gerar o anúncio. Tente novamente." }, 500);
  }
});

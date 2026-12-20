package top.cosine.editor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;

/**
 * 代码助手的大模型通道。
 *
 * 说明白：手机里没有本地大模型，「不接 API 就能思考」这件事做不到。
 * 这里走的是标准 OpenAI 兼容接口（/chat/completions），地址、模型、Key 全部由用户自己填，
 * 支持中转站、国内厂商的兼容端点、本地电脑上的 llama.cpp / Ollama 暴露出来的地址。
 * 不填 Key 就退回 {@link LocalGen} 的模板生成，那部分完全离线。
 */
public final class Ai {

    private Ai() {}

    public interface Cb {
        void done(boolean ok, String content, String err);
    }

    private static final String SYS =
            "你是 cosine 编辑器内置的代码助手。用户在手机上写网页。"
            + "只输出一个完整、可直接运行的 HTML 文件，不要解释、不要 markdown 代码围栏、不要省略号。"
            + "所有 CSS 和 JS 内联在同一个文件里，不引用任何 CDN 和外部资源，离线也要能跑。"
            + "移动端优先，触摸目标不小于 44px，适配 360px 宽度。"
            + "写完后自检一遍：标签闭合、括号配对、变量名不重复、事件都绑上了。";

    /** 后台线程调用，回调也在后台线程，用的人自己切主线程。 */
    public static void ask(final String prompt, final String baseUrl, final String key,
                           final String model, final int timeoutSec, final Cb cb) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    String url = normBase(baseUrl);
                    if (key == null || key.trim().isEmpty()) {
                        cb.done(false, null, "没有填 Key。这台手机里没有本地模型，必须填一个才能真的「思考」着写代码。");
                        return;
                    }
                    JSONObject body = new JSONObject();
                    body.put("model", model == null || model.trim().isEmpty() ? "gpt-4o-mini" : model.trim());
                    body.put("temperature", 0.4);
                    body.put("max_tokens", 4096);
                    JSONArray msgs = new JSONArray();
                    msgs.put(new JSONObject().put("role", "system").put("content", SYS));
                    msgs.put(new JSONObject().put("role", "user").put("content", prompt));
                    body.put("messages", msgs);

                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setRequestMethod("POST");
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(Math.max(30, timeoutSec) * 1000);
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    c.setRequestProperty("Authorization", "Bearer " + key.trim());
                    OutputStream os = c.getOutputStream();
                    os.write(body.toString().getBytes(Charset.forName("UTF-8")));
                    os.flush();
                    os.close();

                    int code = c.getResponseCode();
                    InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
                    String text = readAll(in);
                    if (code >= 400) {
                        cb.done(false, null, "接口返回 " + code + "：" + cut(text, 300));
                        return;
                    }
                    JSONObject jo = new JSONObject(text);
                    JSONArray ch = jo.optJSONArray("choices");
                    if (ch == null || ch.length() == 0) {
                        cb.done(false, null, "返回里没有 choices：" + cut(text, 300));
                        return;
                    }
                    String content = ch.getJSONObject(0).optJSONObject("message") == null
                            ? "" : ch.getJSONObject(0).getJSONObject("message").optString("content", "");
                    content = stripFence(content);
                    if (content.trim().isEmpty()) {
                        cb.done(false, null, "模型返回了空内容");
                        return;
                    }
                    cb.done(true, content, null);
                } catch (Throwable t) {
                    String m = t.getMessage() == null ? t.toString() : t.getMessage();
                    cb.done(false, null, "连不上：" + m);
                }
            }
        }).start();
    }

    /** 只连一次，确认地址和 Key 通不通。 */
    public static void ping(final String baseUrl, final String key, final Cb cb) {
        ask("只回一个字：好", baseUrl, key, null, 30, new Cb() {
            @Override public void done(boolean ok, String content, String err) {
                cb.done(ok, content, err);
            }
        });
    }

    /** 用户可能只填了域名，这里补成标准端点。 */
    private static String normBase(String s) {
        String u = s == null ? "" : s.trim();
        if (u.isEmpty()) u = "https://api.openai.com/v1";
        if (!u.startsWith("http")) u = "https://" + u;
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.endsWith("/chat/completions")) return u;
        return u + "/chat/completions";
    }

    private static String stripFence(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl > 0) t = t.substring(nl + 1);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
        }
        return t.trim();
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        BufferedReader r = new BufferedReader(new InputStreamReader(in, Charset.forName("UTF-8")));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) sb.append(line).append('\n');
        r.close();
        return sb.toString();
    }

    private static String cut(String s, int n) {
        if (s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
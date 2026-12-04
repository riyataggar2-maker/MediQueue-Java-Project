package hospitalqueueproject;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

public class StatusServer {
    private final HospitalQueueGUI gui;
    private final int port;
    private HttpServer server;

    public StatusServer(HospitalQueueGUI gui, int port) {
        this.gui = gui;
        this.port = port;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/status", new StatusHandler());
        server.setExecutor(null);
        server.start();
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    private class StatusHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();
            String token = extractParam(query, "token");

            HospitalQueueGUI.QueueStatusInfo info = gui.getQueueStatus(token);
            String html = buildHtml(info);

            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private static String extractParam(String query, String key) {
        if (query == null) return "";
        for (String pair : query.split("&")) {
            String[] kv = pair.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) {
                try {
                    return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                } catch (Exception e) {
                    return kv[1];
                }
            }
        }
        return "";
    }

    private static String buildHtml(HospitalQueueGUI.QueueStatusInfo info) {
        return "<html><head><title>Queue Status</title>" +
                "<meta http-equiv='refresh' content='10'>" +
                "<style>body{font-family:sans-serif;text-align:center;padding-top:60px;background:#EFF3F2;}" +
                ".card{display:inline-block;background:white;padding:30px 40px;border-radius:16px;" +
                "box-shadow:0 2px 10px rgba(0,0,0,0.1);}" +
                "h1{color:#1D9E75;} p{font-size:18px;color:#1E2A32;}</style></head><body>" +
                "<div class='card'>" +
                "<h1>MediQueue Status</h1>" +
                "<p>Now Serving: <b>" + info.nowServing + "</b></p>" +
                "<p>Next: <b>" + info.nextToken + "</b></p>" +
                "<p>Your Token: <b>" + info.yourToken + "</b></p>" +
                "<p>" + info.message + "</p>" +
                "</div></body></html>";
    }
}
package com.example.demo.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Component
public class TerminalWebSocketHandler extends TextWebSocketHandler {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, SessionTerminal> sessionTerminals = new HashMap<>();

    private static class SessionTerminal {
        Process process;
        InputStream stdin;
        OutputStream stdout;

        void close() {
            try {
                if (stdout != null)
                    stdout.close();
                if (stdin != null)
                    stdin.close();
                if (process != null)
                    process.destroy();
            } catch (IOException e) {
                log.error("Error closing terminal: {}", e.getMessage());
            }
        }
    }

    @Override
    public void afterConnectionEstablished(@NonNull WebSocketSession session) throws Exception {
        log.info("Terminal WebSocket connected: {}", session.getId());

        try {
            String osName = System.getProperty("os.name").toLowerCase();
            ProcessBuilder pb = new ProcessBuilder(osName.contains("win") ? "cmd.exe" : "/bin/bash");
            pb.redirectErrorStream(true);

            Process process = pb.start();
            SessionTerminal term = new SessionTerminal();
            term.process = process;
            term.stdin = process.getInputStream();
            term.stdout = process.getOutputStream();

            sessionTerminals.put(session.getId(), term);

            executor.execute(() -> {
                try {
                    readAndSendOutput(session, term);
                } catch (Exception e) {
                    log.error("Error in terminal read thread: {}", e.getMessage());
                }
            });

            session.sendMessage(new TextMessage("\u001b[36m\uD83D\uDDA5\uFE0F WenChat Terminal v1.0\u001b[0m\r\n\r\n"));
            log.info("Terminal started for session: {}", session.getId());

        } catch (Exception e) {
            log.error("Failed to start terminal: {}", e.getMessage(), e);
            session.sendMessage(new TextMessage("Error starting terminal: " + e.getMessage() + "\n"));
            session.close();
        }
    }

    @Override
    protected void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) throws Exception {
        SessionTerminal term = sessionTerminals.get(session.getId());
        if (term == null) {
            log.warn("No terminal found for session: {}", session.getId());
            return;
        }

        String data = message.getPayload();
        log.debug("Terminal input ({}): {}", session.getId(), data.replaceAll("\n", "\\\\n").replaceAll("\r", "\\\\r"));

        try {
            term.stdout.write(data.getBytes(StandardCharsets.UTF_8));
            term.stdout.flush();
            log.debug("Input sent successfully to terminal");
        } catch (IOException e) {
            log.error("Error sending input to terminal: {}", e.getMessage());
        }
    }

    private void readAndSendOutput(WebSocketSession session, SessionTerminal term) {
        byte[] buffer = new byte[4096];
        try {
            int bytesRead;
            while ((bytesRead = term.stdin.read(buffer)) != -1) {
                if (!session.isOpen())
                    break;

                String output = new String(buffer, 0, bytesRead, StandardCharsets.UTF_8);
                session.sendMessage(new TextMessage(output));
            }
        } catch (IOException e) {
            log.debug("Terminal stream closed: {}", e.getMessage());
        } finally {
            try {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage("\n\u001b[33m[Terminal closed]\u001b[0m\n"));
                    session.close();
                }
            } catch (IOException e) {
                log.debug("Error closing session: {}", e.getMessage());
            }
        }
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session,
            @NonNull org.springframework.web.socket.CloseStatus status) {
        log.info("Terminal WebSocket disconnected: {}", session.getId());
        SessionTerminal term = sessionTerminals.remove(session.getId());
        if (term != null) {
            term.close();
        }
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) {
        log.error("Terminal WebSocket error: {}", exception.getMessage());
        SessionTerminal term = sessionTerminals.remove(session.getId());
        if (term != null) {
            term.close();
        }
    }
}

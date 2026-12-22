package com.zenvia.rental.payment.gateway;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import static java.nio.charset.StandardCharsets.ISO_8859_1;

// Local SMTP fixture. Messages are captured in memory and never forwarded.
final class TestMailbox implements AutoCloseable {
    private final ServerSocket server;
    final List<byte[]> messages = new CopyOnWriteArrayList<>();
    volatile boolean reject;

    TestMailbox() throws IOException {
        server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        Thread.startVirtualThread(() -> {
            while (!server.isClosed()) {
                try (var socket = server.accept()) {
                    receive(socket);
                } catch (IOException failure) {
                    if (!server.isClosed()) throw new UncheckedIOException(failure);
                }
            }
        });
    }

    int port() { return server.getLocalPort(); }
    void reset() {
        messages.clear();
        reject = false;
    }

    private void receive(Socket socket) throws IOException {
        socket.setSoTimeout(5000);
        var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), ISO_8859_1));
        var writer = new PrintWriter(socket.getOutputStream(), true, ISO_8859_1);
        writer.println("220 localhost");
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.equals("QUIT")) {
                writer.println("221 bye");
                return;
            } else if (line.equals("DATA")) {
                if (reject) {
                    writer.println("451 temporarily unavailable");
                    continue;
                }
                writer.println("354 send message");
                var message = new StringBuilder();
                while ((line = reader.readLine()) != null && !line.equals(".")) {
                    message.append(line.startsWith("..") ? line.substring(1) : line).append("\r\n");
                }
                messages.add(message.toString().getBytes(ISO_8859_1));
                writer.println("250 accepted");
            } else {
                writer.println("250 OK");
            }
        }
    }

    @Override public void close() throws IOException { server.close(); }
}

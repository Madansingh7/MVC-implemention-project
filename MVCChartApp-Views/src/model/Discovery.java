package model;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

public final class Discovery {
    public static final int PORT = 5051;
    private static final String REQUEST = "MVC_SPLIT_DISCOVER_1";
    private static final String RESPONSE = "MVC_SPLIT_MODEL_1";

    /** Prevents creation of instances of this discovery utility. */
    private Discovery() {}

    /** Sends discovery requests to the given UDP port and returns the Models that replied, once per Model ID. */
    public static List<ModelReference> find(int port) {
        var found = new LinkedHashMap<String, ModelReference>();
        try (var socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            byte[] request = REQUEST.getBytes(StandardCharsets.UTF_8);
            var destinations = new HashSet<InetAddress>();
            destinations.add(InetAddress.getByName("127.0.0.1"));
            destinations.add(InetAddress.getByName("255.255.255.255"));
            for (var network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp()) continue;
                for (var address : network.getInterfaceAddresses()) {
                    if (address.getBroadcast() != null) destinations.add(address.getBroadcast());
                }
            }
            for (var address : destinations) {
                try { socket.send(new DatagramPacket(request, request.length, address, port)); }
                catch (IOException ignored) { }
            }

            long deadline = System.nanoTime() + 1_200_000_000L;
            while (System.nanoTime() < deadline) {
                socket.setSoTimeout(Math.max(1, (int) ((deadline - System.nanoTime()) / 1_000_000)));
                var reply = new DatagramPacket(new byte[512], 512);
                try { socket.receive(reply); } catch (SocketTimeoutException timeout) { break; }
                String[] fields = packetText(reply).split("\t", -1);
                if (fields.length == 4 && fields[0].equals(RESPONSE)) {
                    try {
                        var entry = new ModelReference(fields[1], fields[2], reply.getAddress().getHostAddress(),
                                Integer.parseInt(fields[3]));
                        found.putIfAbsent(entry.id(), entry);
                    } catch (IllegalArgumentException ignored) { }
                }
            }
        } catch (IOException ignored) { }
        return List.copyOf(found.values());
    }

    /** Uses the supplied UDP socket and Model details to reply to discovery requests until the socket closes. */
    public static void announce(DatagramSocket socket, ModelReference model) throws IOException {
        byte[] reply = String.join("\t", RESPONSE, model.name(), model.id(), Integer.toString(model.port()))
                .getBytes(StandardCharsets.UTF_8);
        while (!socket.isClosed()) {
            var request = new DatagramPacket(new byte[64], 64);
            socket.receive(request);
            if (packetText(request).equals(REQUEST)) {
                socket.send(new DatagramPacket(reply, reply.length, request.getSocketAddress()));
            }
        }
    }

    /** Decodes the received bytes of the given datagram and returns the UTF-8 text. */
    private static String packetText(DatagramPacket packet) {
        return new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8);
    }
}

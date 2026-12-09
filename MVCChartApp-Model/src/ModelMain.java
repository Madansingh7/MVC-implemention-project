import controller.SharedController;
import model.DataModel;
import model.Discovery;
import model.LocalDevice;
import model.ViewKind;

import java.io.IOException;
import java.net.BindException;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.Scanner;
import java.util.stream.Collectors;

public final class ModelMain {
    private static final int DEFAULT_PORT = 5050;

    /** Starts the Model and runs its terminal commands. The command-line arguments are unused. */
    public static void main(String[] args) throws IOException {
        String name = "MVC Charts on " + LocalDevice.name();
        var random = new SecureRandom();
        String id = String.format(Locale.ROOT, "%06X", random.nextInt(0x1000000));
        String password = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));

        try (var input = new Scanner(System.in);
             var model = new DataModel(Path.of("data"));
             var controller = openController(model, name, id, password)) {
            controller.start();
            boolean discovery = advertise(controller);
            printDetails(controller, password, discovery);
            System.out.println("Commands: data, set, list, history, details, quit");
            while (input.hasNextLine()) {
                String command = input.nextLine().strip();
                switch (command.toLowerCase(Locale.ROOT)) {
                    case "quit", "q" -> { return; }
                    case "data" -> printData(model);
                    case "set" -> edit(input, model, controller);
                    case "list" -> {
                        var views = controller.availableSessions();
                        System.out.println("Connected views: " + views.size() + " | Revision " + controller.revision());
                        views.forEach(System.out::println);
                    }
                    case "history" -> printHistory(model);
                    case "details" -> printDetails(controller, password, discovery);
                    case "" -> { }
                    default -> System.out.println("Commands: data, set, list, history, details, quit");
                }
            }
        } catch (IOException error) {
            System.out.println("The Model could not start or continue. " + error.getMessage());
        }
    }

    /** Opens a controller for the model, name, ID and password. Returns it on the default TCP port or a free fallback port. */
    private static SharedController openController(DataModel model, String name, String id, String password) throws IOException {
        try {
            return new SharedController(model, name, id, password, DEFAULT_PORT);
        } catch (BindException occupied) {
            return new SharedController(model, name, id, password, 0);
        }
    }

    /** Starts UDP discovery for the given controller. Returns true if discovery starts. */
    private static boolean advertise(SharedController controller) {
        try {
            controller.startDiscovery(Discovery.PORT);
            return true;
        } catch (IOException error) {
            System.out.println("Automatic discovery is unavailable. The Views can enter the IP and port manually.");
            return false;
        }
    }

    /** Prints the controller's join details, password and available addresses. The discovery flag controls whether the UDP port is shown. */
    private static void printDetails(SharedController controller, String password, boolean discovery) {
        var ref = controller.reference();
        System.out.println("\nModel ready. Keep this terminal running.");
        System.out.println("Model: " + ref.name());
        System.out.println("Model ID: " + ref.id());
        System.out.println("Password: " + password);
        System.out.println("TCP port: " + ref.port());
        try {
            var networks = Collections.list(NetworkInterface.getNetworkInterfaces());
            networks.sort(Comparator.comparing((NetworkInterface network) -> network.getDisplayName() == null
                    || !network.getDisplayName().toLowerCase(Locale.ROOT).contains("tailscale")));
            for (var network : networks) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (var address : Collections.list(network.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        System.out.println("Model PC IP: " + address.getHostAddress() + " (" + network.getDisplayName() + ")");
                    }
                }
            }
        } catch (IOException error) {
            System.out.println("Network addresses could not be listed. Check the Model PC's network settings.");
        }
        System.out.println("Local test IP: 127.0.0.1");
        if (discovery) System.out.println("LAN discovery: UDP " + Discovery.PORT);
        System.out.println("Available views: " + Arrays.stream(ViewKind.values()).map(ViewKind::title).collect(Collectors.joining(", ")));
        System.out.println("Head priority window: " + controller.priorityWindowMillis() + " ms");
    }

    /** Reads a category and value from the terminal, submits them at the Model's current revision and prints the controller's result. */
    private static void edit(Scanner input, DataModel model, SharedController controller) {
        long revision = model.getData().version();
        System.out.println("Preparing a head edit at revision " + revision + ".");
        String category = prompt(input, "Category (blank cancels): ");
        if (category == null || category.isBlank()) return;
        String value = prompt(input, "New value (press Enter to submit): ");
        if (value == null || value.isBlank()) return;
        try {
            var result = controller.setFromHead(revision, category, value).join();
            System.out.println((result.saved() ? "Accepted. " : "Edit rejected. ") + result.message());
        } catch (IllegalArgumentException error) {
            System.out.println("Edit rejected. " + error.getMessage());
        }
    }

    /** Prints the given Model's current revision and category values. */
    private static void printData(DataModel model) {
        var state = model.getData();
        System.out.println("Current revision " + state.version());
        for (var row : state.data().entrySet()) System.out.println(row.getKey() + " = " + row.getValue());
    }

    /** Prints the given Model's saved history or a message when it is empty or unreadable. */
    private static void printHistory(DataModel model) {
        try {
            var history = model.recentChanges();
            if (history.isEmpty()) System.out.println("No saved changes yet.");
            history.forEach(System.out::println);
        } catch (IOException error) {
            System.out.println("Could not read saved history. " + error.getMessage());
        }
    }

    /** Prints the label and reads from the scanner. Returns trimmed input or null at end of input. */
    private static String prompt(Scanner input, String label) {
        System.out.print(label);
        System.out.flush();
        return input.hasNextLine() ? input.nextLine().strip() : null;
    }
}

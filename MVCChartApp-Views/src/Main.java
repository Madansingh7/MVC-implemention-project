import app.ViewMain;
import model.Discovery;
import model.LocalDevice;
import model.ModelClient;
import model.ModelReference;
import model.ViewKind;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

public final class Main {
    /** Takes an optional View type argument or prompts for one. Logs in to the chosen Model and opens the editable window. */
    public static void main(String[] args) throws Exception {
        try (var input = new Scanner(System.in)) {
            ViewKind kind = args.length == 0 ? selectView(input) : ViewKind.valueOf(args[0].toUpperCase(Locale.ROOT));
            if (kind == null) return;
            System.out.println("MVC Views — " + kind.title());

            while (true) {
                ModelReference model = selectModel(input);
                if (model == null) return;
                String password = prompt(input, "Password from the Model terminal: ");
                if (password == null) return;
                try {
                    var client = new ModelClient(model, password, LocalDevice.name(), kind);
                    try {
                        ViewMain.open(client, kind);
                    } catch (Exception error) {
                        client.close();
                        throw error;
                    }
                    System.out.println("Connected to " + client.model());
                    System.out.println("Opened editable " + kind.title() + ".");
                    return;
                } catch (IOException | IllegalArgumentException error) {
                    System.out.println("Could not join: " + error.getMessage());
                    System.out.println("Check the running Model's current IP, port, ID and password.");
                }
            }
        }
    }

    /** Reads a menu choice from the scanner and returns the selected View type, or null on quit. */
    private static ViewKind selectView(Scanner input) {
        System.out.println("1  Data Sheet");
        System.out.println("2  Pie Chart");
        System.out.println("3  Bar Chart");
        while (true) {
            String choice = prompt(input, "Choose one view (1-3), or Q to quit: ");
            if (quit(choice)) return null;
            if (choice.matches("[1-3]")) return ViewKind.values()[Integer.parseInt(choice) - 1];
            System.out.println("Enter 1, 2 or 3.");
        }
    }

    /** Reads discovery or manual selections from the scanner. Returns the chosen Model reference or null on quit. */
    private static ModelReference selectModel(Scanner input) {
        while (true) {
            System.out.println("\nLooking for available Models on this network...");
            List<ModelReference> models = Discovery.find(Discovery.PORT);
            if (models.isEmpty()) System.out.println("No Models found automatically. Select M for a manual address.");
            for (int index = 0; index < models.size(); index++) {
                System.out.println((index + 1) + "  " + models.get(index));
            }
            String choice = prompt(input, "Model number, M for manual (also Tailscale), R to rescan, or Q to quit: ");
            if (quit(choice)) return null;
            if (choice.equalsIgnoreCase("r")) continue;
            if (choice.equalsIgnoreCase("m")) {
                String id = prompt(input, "Model ID: ");
                String host = prompt(input, "Model PC IP: ");
                String port = prompt(input, "TCP port (Enter for 5050): ");
                if (id == null || host == null || port == null) return null;
                try {
                    return new ModelReference("Manual Model", id, host, port.isEmpty() ? 5050 : Integer.parseInt(port));
                } catch (IllegalArgumentException error) {
                    System.out.println("Enter the Model ID, IP address and TCP port printed by the Model.");
                    continue;
                }
            }
            try {
                int index = Integer.parseInt(choice) - 1;
                if (index >= 0 && index < models.size()) return models.get(index);
            } catch (NumberFormatException ignored) { }
            System.out.println("Choose a displayed Model number or M.");
        }
    }

    /** Prints the label and reads from the scanner. Returns trimmed input or null at end of input. */
    private static String prompt(Scanner input, String label) {
        System.out.print(label);
        System.out.flush();
        return input.hasNextLine() ? input.nextLine().strip() : null;
    }

    /** Returns true when the given input is missing or equals Q, ignoring case. */
    private static boolean quit(String value) {
        return value == null || value.equalsIgnoreCase("q");
    }
}

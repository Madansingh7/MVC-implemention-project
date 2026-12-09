# MVC Charts

The **Model** project runs the central data, one shared Controller, and the head terminal. The **Views** project opens one editable Swing view per run. Both ZIPs require JDK 21 or later and the **Extension Pack for Java** in VS Code.

## Start the Model

1. On the head PC, extract **MVCChartApp-Model.zip** and open its extracted project folder with **File > Open Folder** in VS Code.
2. Open `src/ModelMain.java` and click **Run** above `main`. The **Terminal** prints the Model name, Model ID, password, IP addresses, and actual TCP port.
3. Keep this terminal open. Type `list` to see the connected views, `data` to see the current revision and values, and `history` to see accepted changes.

## Open a View

1. On a view PC, extract **MVCChartApp-Views.zip** and open its extracted project folder in VS Code.
2. Open `src/Main.java` and click **Run** above `main`. In the **Terminal**, choose **1** for Data Sheet, **2** for Pie Chart, or **3** for Bar Chart. Each run opens its own window and network connection. To open another view, launch it again or use the named launch configurations in **Run and Debug**.
3. On the **same Wi-Fi**, select the Model by number and enter its password. If discovery is blocked, choose **M** and enter the Model ID, the head's Wi-Fi IP, and its TCP port, followed by its password.
4. On **Tailscale**, choose **M** and enter the Model ID, the head's **Tailscale IPv4 address** (usually `100.x.x.x`), the TCP port, and the password. Both PCs need to be connected to Tailscale. The Viewer needs access to the Model PC. If you swap the head later, share access to that PC too. [Tailscale device sharing](https://tailscale.com/docs/features/sharing)
5. Change a value in the View and check `data` or another View. Accepted changes update all views connected to that Model.

Use **one running Model for each shared data set**. Open the extracted project folders so VS Code can compile all the Java sources. Run **ModelMain** only on the head PC and **Main** from the Views project on each View PC. Use the current ID, password and printed TCP port whenever the Model restarts. If campus Wi-Fi blocks PC-to-PC traffic, use a trusted hotspot or Tailscale. The TCP/UDP details are the printed TCP port (usually 5050) and port 5051 for LAN discovery. On Windows, allow the Model TCP port on the network being used if Windows Firewall blocks the connection.

## Demonstrate conflicts

The Model opens a **250 ms window** when it receives the first edit for the current revision. Within that window, a valid edit from the **Model terminal** has priority. For competing View edits, the first valid arrival is accepted. The winning edit advances the shared revision. Other edits based on the older revision receive a message naming the requested change, why it lost, the latest revision, and the current value or category status. A head edit submitted on an old revision after the window gets the same stale-edit check.

### Two Views

1. Open a Pie Chart on two PCs. Pick the same category and type different values before clicking **Update** on either PC.
2. Submit both changes. The winning value appears in both charts. The rejected View explains whether another PC won in its window or the Model had already advanced.

### Model terminal versus a View

1. On the Model terminal, type `set`, press **Enter**, and enter the category. Type a new value and hold off pressing **Enter**.
2. In a remote Pie Chart, select the same category and type a different value. Submit both on a countdown. Inside the **250 ms arrival window at the Model**, the head's valid value wins. If the View's edit arrives and is committed before the head's edit reaches the Model, the head receives a stale-edit message.
3. Type `data` or `history` on the head to confirm the saved value. To retry, start a fresh edit with the latest data.

The Model saves data and accepted edit history in its `data/` folder. When upgrading on the same head PC, stop the old project and copy its `data/` folder into the extracted Model project if you want to carry over the saved values. Keep the files in the Model project folder during the demo.

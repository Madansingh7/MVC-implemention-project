# Distributed MVC Chart Application

Edit a value in a Java Swing data sheet, pie chart, or bar chart. One shared Model saves the change and sends the latest values to every connected window. Run everything on one computer, on the same Wi-Fi, or across networks with Tailscale.

![Animated example. A Data Sheet sends a change of X from 40 to 55. The running Model saves revision 6 and refreshes the Data Sheet, Pie Chart and Bar Chart.](docs/images/live-update.gif)

*Illustration of one accepted edit. Each window receives the same saved revision.*

[Install](#what-to-install) · [Run](#quick-start) · [Connect](#choose-a-connection) · [Demo](#try-a-demo) · [Diagrams](#project-diagrams) · [Troubleshoot](#troubleshoot)

## What to install

| Install | When you need it |
| --- | --- |
| [JDK 21 or later](https://learn.microsoft.com/en-us/java/openjdk/download) | Required on every PC running the Model or a View. It includes both `java` and `javac`. |
| [VS Code](https://code.visualstudio.com/download) and [Extension Pack for Java](https://marketplace.visualstudio.com/items?itemName=vscjava.vscode-java-pack) | Recommended for running from the editor and using the included launch configurations. |
| [Git for Windows](https://git-scm.com/downloads/win) | Optional. Use it to clone or update this repository. You can also download it as a ZIP. |
| [Tailscale for Windows](https://tailscale.com/docs/install/windows) | Optional. Install it on the Model PC and each View PC that will connect through Tailscale. |

Open a new terminal after installing the JDK and run `java -version` and `javac -version`. Both should report version **21 or later**. The project uses the Java standard library and Swing. It builds with the JDK alone.

## Quick start

### 1. Get the project

Use **Code → Download ZIP** on GitHub and extract it, or clone one repository containing both projects.

```powershell
git clone https://github.com/Madansingh7/MVC-implemention-project.git
cd MVC-implemention-project
```

### 2. Start the Model

Open [MVCChartApp-Model](MVCChartApp-Model/) as a folder in VS Code, then choose **Run and Debug → Start Model**. You can also open [`ModelMain.java`](MVCChartApp-Model/src/ModelMain.java) and click **Run** above `main`.

Keep the Model terminal open. It prints the **Model ID**, **password/PIN**, **IP addresses**, and **TCP port** for the current run. Start one Model per shared data set.

### 3. Open a View

Open [MVCChartApp-Views](MVCChartApp-Views/) as a folder in a second VS Code window. Choose **Run and Debug → Choose a View**, or click **Run** above `main` in [`Main.java`](MVCChartApp-Views/src/Main.java). Select **1** for Data Sheet, **2** for Pie Chart, or **3** for Bar Chart. The named launch options can open a specific View directly.

Select the Model using one of the connection methods below, then enter the current PIN. To see two windows update together, open another View in a second run and connect it to the same Model.

<details>
<summary><strong>Run without VS Code using PowerShell</strong></summary>

Run each block in a separate PowerShell terminal starting in the repository root. Keep the first one open.

**Model terminal**

```powershell
Set-Location MVCChartApp-Model
$sources = (Get-ChildItem -Path src -Recurse -Filter '*.java' -File).FullName
javac --release 21 -encoding UTF-8 -d out $sources
if ($LASTEXITCODE -eq 0) { java -cp out ModelMain }
```

**View terminal**

```powershell
Set-Location MVCChartApp-Views
$sources = (Get-ChildItem -Path src -Recurse -Filter '*.java' -File).FullName
javac --release 21 -encoding UTF-8 -d out $sources
if ($LASTEXITCODE -eq 0) { java -cp out Main }
```

To open a specific View directly, use `java -cp out Main SHEET`, `java -cp out Main PIE`, or `java -cp out Main BAR`. Each project compiles separately because both contain some classes with the same package and name.

</details>

## Choose a connection

| Where the View is running | What to enter |
| --- | --- |
| **Same PC as the Model** | Use a discovered Model or choose **M** and enter `127.0.0.1`, the printed Model ID and port, then the PIN. |
| **Another PC on the same Wi-Fi** | Choose the Model from the list. If it is missing, choose **M** and enter the head PC’s Wi-Fi IPv4 address, printed Model ID and port, then the PIN. |
| **Another network using Tailscale** | Choose **M** and enter the head PC’s Tailscale IPv4 address, printed Model ID and port, then the PIN. |

### Tailscale setup

1. Install Tailscale on the head PC that runs the Model and on each View PC that needs the Tailscale route. Open it and sign in.
2. Give the View PC access to the head PC through the same tailnet or through Tailscale machine sharing. If someone else is using their own account, share the head PC with them and have them accept the invitation. [Tailscale machine sharing](https://tailscale.com/docs/features/sharing)
3. On the head PC, copy the Tailscale IPv4 address from the Tailscale app or run `tailscale ip -4`. On the View PC, choose **M** and use that address with the Model terminal’s current ID, TCP port, and PIN.

**Switch between routes** by closing and reopening the View with the other address. A LAN View and a Tailscale View can connect to the same running Model at the same time. Each window has its own TCP connection and sees the same saved data.

**Ports.** TCP carries login, edits, results, and data updates. The Model usually listens on **TCP 5050**. If that port is occupied, it selects another port and prints it. Local discovery uses **UDP 5051**. The manual **M** option connects directly to the entered TCP address.

## Try a demo

1. Start the Model and open a Data Sheet and a Bar Chart. Connect them to the same Model.
2. Edit an existing value in the Data Sheet and confirm the edit. The Bar Chart refreshes when it receives the new snapshot.
3. Type `data` in the Model terminal to see the current values and revision. Type `history` to see the saved change or `list` to see the connected Views.
4. For a conflict demo, prepare two different edits against the same revision and submit them close together. The first valid View edit wins unless a valid head-terminal edit arrives in the same **250 ms** batch for that revision. After a winning change is saved, edits based on the previous revision are rejected.
5. Close a View to end its connection. Type `quit` in the Model terminal when finished. Data saved in `MVCChartApp-Model/data/` loads the next time you start the Model from that project folder.

## Project diagrams

### Deployment

One head PC runs the Model and Controller. Each window can run on that PC or on a different one. TCP carries edits to the head and updates back to each View.

```mermaid
flowchart LR
    subgraph Head["Head PC"]
        direction TB
        T["Model terminal"] --> C["SharedController"]
        C <--> M["DataModel"]
        M --> L[("ChangeLog on disk")]
    end
    subgraph Views["Independent View programs"]
        direction TB
        S["Data Sheet"]
        P["Pie Chart"]
        B["Bar Chart"]
    end
    S <-->|"TCP"| C
    P <-->|"TCP"| C
    B <-->|"TCP"| C
```

### MVC classes and window hierarchy

Hollow triangles point to the parent class. The two ZIP projects each have an `Observer` class. The Model-side `Session` observes the saved data. On the Views side, `ModelClient` notifies the Swing `View`.

```mermaid
classDiagram
    direction LR
    class HeadObserver["Observer (Model)"]
    class WindowObserver["Observer (Views)"]
    class DataModel {
        +attach(observer)
        +getData()
        +service()
        +notifyObservers()
    }
    class View {
        +initialize(client)
        +update(snapshot)
    }
    HeadObserver <|-- Session
    WindowObserver <|-- View
    View <|-- SheetView
    View <|-- ChartView
    ChartView <|-- PieView
    ChartView <|-- BarView
    SharedController --> EditArbiter : submits edits
    SharedController --> Session : tracks connections
    EditArbiter --> DataModel : calls service
    DataModel --> ChangeLog : saves changes
    DataModel --> HeadObserver : calls update
    ModelClient --> WindowObserver : calls update
```

### Join, edit, and refresh sequence

Read from top to bottom. This example shows one accepted edit. The Model sends a fresh snapshot to all connected Views, including windows that did not make the edit.

```mermaid
sequenceDiagram
    participant A as Editing View
    participant C as SharedController
    participant E as EditArbiter
    participant M as DataModel
    participant L as ChangeLog
    participant B as Other View
    A-)C: JOIN with Model ID and PIN
    C-->>A: OK
    C->>M: Attach Session
    M->>C: Give Session the current snapshot
    C-)A: DATA revision 5
    A-)C: EDIT X = 55 at revision 5
    C->>E: Queue the edit
    E->>M: Apply the winning edit
    M->>L: Save revision 6
    M->>C: Notify Sessions with revision 6
    C-)A: DATA revision 6
    C-)B: DATA revision 6
    C-)A: RESULT accepted
```

### Start-to-finish flow

```mermaid
flowchart TD
    A["Start Model and load saved data"] --> B["Open a View and select a route"]
    B --> C{"TCP login accepted?"}
    C -->|No| D["Check the connection details and retry"]
    D --> B
    C -->|Yes| E["Open window with first snapshot"]
    E --> F{"Next action?"}
    F -->|Edit| G{"Does the edit win and pass validation?"}
    G -->|Yes| H["Save the change and refresh every View"]
    G -->|No| I["Show the rejection in the editing View"]
    H --> F
    I --> F
    F -->|Close window| J["Detach its Session"]
```

## Where the code lives

| What to look for | Source files |
| --- | --- |
| Model startup and terminal | [`ModelMain.java`](MVCChartApp-Model/src/ModelMain.java) |
| Connections, login, and edit order | [`SharedController.java`](MVCChartApp-Model/src/controller/SharedController.java), [`EditArbiter.java`](MVCChartApp-Model/src/controller/EditArbiter.java) |
| Model values, snapshots, and saved changes | [`DataModel.java`](MVCChartApp-Model/src/model/DataModel.java), [`Snapshot.java`](MVCChartApp-Model/src/model/Snapshot.java), [`ChangeLog.java`](MVCChartApp-Model/src/model/ChangeLog.java) |
| View startup and TCP client | [`Main.java`](MVCChartApp-Views/src/Main.java), [`ViewMain.java`](MVCChartApp-Views/src/app/ViewMain.java), [`ModelClient.java`](MVCChartApp-Views/src/model/ModelClient.java), [`ControllerConnection.java`](MVCChartApp-Views/src/model/ControllerConnection.java) |
| Swing windows and edit controls | [`SheetView.java`](MVCChartApp-Views/src/view/SheetView.java), [`PieView.java`](MVCChartApp-Views/src/view/PieView.java), [`BarView.java`](MVCChartApp-Views/src/view/BarView.java), [`ViewInput.java`](MVCChartApp-Views/src/view/ViewInput.java) |

## Troubleshoot

| What you see | What to check |
| --- | --- |
| Java will not run or compile | Run `java -version` and `javac -version`. In VS Code, open the Model or Views project folder and check **Java: Configure Java Runtime**. |
| The Model does not appear in the list | Use **M** with the correct IP and printed TCP port. Wi-Fi client isolation or a firewall can block UDP discovery. |
| The TCP connection times out | Confirm that the Model terminal is still running and you are using its actual port. Check Windows Firewall on the head PC and Tailscale access if using that route. |
| The login is rejected after restart | Read the fresh ID and PIN from the restarted Model terminal and reconnect. |
| An edit is rejected after another window changes the value | Read the result, check the latest value shown in your View, and submit the intended change again. |

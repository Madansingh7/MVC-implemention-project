# SE MVC Final

The Model and Views belong to one distributed MVC chart application. Start the Model first, then run one or more Views to open a Data Sheet, Pie Chart, or Bar Chart.

| Project | Start file | Role |
| --- | --- | --- |
| [MVCChartApp-Model](MVCChartApp-Model/) | [`src/ModelMain.java`](MVCChartApp-Model/src/ModelMain.java) | Runs the shared Model and Controller. |
| [MVCChartApp-Views](MVCChartApp-Views/) | [`src/Main.java`](MVCChartApp-Views/src/Main.java) | Connects to the Model and opens the selected View. |

Use JDK 21 or later and the Extension Pack for Java in VS Code. Open each project folder in VS Code to use its own launch settings. When the Model is running, use the connection details it prints to join from a View. The [Model project guide](MVCChartApp-Model/README.md) covers same-Wi-Fi and Tailscale connections and the edit demonstration.

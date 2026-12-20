# faux-person-fx

A desktop app that generates random names and people with
[faux-person](https://github.com/tauasa/faux-person), lists every company and
event venue it has, and shows them in tables you can sort by any column. Built with Java 21,
Spring Boot and JavaFX.

![Screenshot](screenshot.png)

## Download

Each [release](https://github.com/tauasa/faux-person-fx/releases) has a jar
for each platform. The latest is
[0.10.0](https://github.com/tauasa/faux-person-fx/releases/tag/v0.10.0). Take the one for yours, then, with Java 21 or later
installed:

```bash
java -jar faux-person-fx-<version>-<platform>.jar
```

| Platform | Jar |
|---|---|
| Windows (x64) | `windows-x64` |
| Linux (x64) | `linux-x64` |
| Linux (ARM64) | `linux-aarch64` |
| macOS (Apple Silicon) | `macos-aarch64` |
| macOS (Intel) | `macos-x64` |

`SHA256SUMS` lists each jar's checksum. [RELEASING.md](RELEASING.md) says how
a release is built.

## Run it

Needs JDK 21 or later on `PATH`, and Maven. JavaFX comes from Maven, so
there's nothing else to install. Both scripts refuse an older `java` with a
message saying so.

```bash
./run.sh              # macOS / Linux, from bash or zsh
./run.ps1             # from a PowerShell prompt (Windows PowerShell 5.1 or PowerShell 7)
pwsh run.ps1          # PowerShell 7 from another shell
```

Each builds the fat jar on the first run, and again whenever the source is
newer than the jar, then starts it. Add `--rebuild` (or `-Rebuild` in
PowerShell) to force a clean build. Any other arguments go to the app, such
as `--faux.fx.default-count=250`. Set `FAUX_FX_JAVA_OPTS` (e.g. `-Xmx2g`) to
pass options to the JVM. The scripts skip the tests to start faster; `mvn
verify` runs them. If PowerShell blocks the script, run
`powershell -ExecutionPolicy Bypass -File run.ps1`, or
`pwsh -ExecutionPolicy Bypass -File run.ps1`.

A splash screen with a progress bar shows while Spring starts and
faux-person loads its name and place data, and closes once the main window
is up.

Or drive Maven directly:

```bash
mvn spring-boot:run                 # from source
# or
mvn package
java -jar target/faux-person-fx.jar # the fat jar
```

The fat jar holds the JavaFX build for the platform that built it, so build it
on the platform you'll run it on. JavaFX prints `Unsupported JavaFX
configuration: classes were loaded from 'unnamed module'` on start. That's
expected for a classpath jar and does no harm.

## Use it

1. Pick a tab: **Names**, **Companies**, **Venues** or **People**.
2. Choose a **Count**, from 10 to 5,000 (or fewer, when `max-count` is
   lower), and for names or people a **Region** (`Mixed` draws from all of
   them).
3. Leave **Seed** blank for random rows, or type one. Once the rows are made
   the seed box shows the seed behind them, and each tab shows its own.
   Generate with the box as it stands repeats that seed; press **Random** to
   clear it for a new one. The status bar at the bottom shows the seed too,
   with a copy icon beside it that puts the seed on the clipboard.
4. **Click the seed box** to see that tab's earlier runs, newest first, each
   with its count and settings. Choose one and it puts the seed, count,
   region and real-companies switch back, then press Generate to make the
   same rows again. The list is kept between sessions (see Settings). A run
   made from a company's dialog is listed like any other, and makes the same
   people again, each with their own employer rather than that company.
5. Tick **Real companies** for real employer names and email domains. Left
   off, employers are marked `[faux]` and live under `.example`, which never
   delivers mail.
6. Press **Generate** (or Enter). It replaces that tab's rows. The other
   tabs keep theirs.

The **Companies** tab works like faux-person-web's: it doesn't generate
companies, it lists all 20,000 companies faux-person has, each once, in an order
the seed decides, as soon as you open it. In place of Count and Region it
has a **Name** box, and **Filter** in place of Generate: type `Ora` and press
Filter (or Enter) to keep only the companies whose name starts with Ora, in
any case. Leave it blank for every company. When nothing matches, the table
says **No Matches**. The list shows a page at a time, 100 rows by default;
**Rows per page** below it offers 25, 50, 100 or 250, beside First,
Previous, Next and Last. Sorting by a column sorts the whole list, and Save
writes every company in it, not just the page. Edit > Select All and Copy
act on the page shown. The seed history keeps the
seed and the real-companies switch, not the name filter: choosing a past
Companies seed empties the Name box, so Filter lists every company in that
seed's order.

The **Venues** tab works the same way for faux-person's 18,073 event venues
in the Americas, Europe and Asia: convention centers, arenas, concert halls,
theatres and the like. Each has its kind, street where the data has one,
city, state (US only), postal code, country, coordinates, website, capacity
(0 where the data doesn't say) and a short description. There the switch
reads **Real venues**: ticked, real venue names and websites; left off,
`[faux]` names and websites under `.example`. Double-click a venue to see
every field in a dialog.

### Menus

The menu bar is at the top of the window, on every platform. Shortcuts use
Cmd on macOS and Ctrl elsewhere.

| Menu | Item | Does |
|---|---|---|
| File | Generate (Shortcut+G) | Same as the Generate button |
| File | Save… (Shortcut+S) | Saves every row of the current tab, in the order shown, as CSV, pipe-delimited or JSON, zipped by default. See below |
| File | Exit | Closes the app |
| Edit | Copy (Shortcut+C) | Copies the selected rows, with a header line, as tab-separated text that pastes into a spreadsheet as columns. In a text box, copies its text instead |
| Edit | Select All (Shortcut+A) | Selects every row in the tab, or all the text in a text box |
| Edit | Clear Tab | Same as the Clear button |
| View | People, Companies, Venues, Names (Shortcut+1, 2, 3, 4) | Switches tab. The tabs run in the same order, and the window opens on People |
| View | Appearance > Light, Dark, System | Switches the look of the whole app, dialogs included. System follows your operating system's light or dark setting, and checks it again when the window comes back to the front. The choice is remembered |
| Help | About faux-person-fx | The version, the license, the licenses of what it's built with, and links to the GitHub project and tauasa.org |

On macOS the screen's menu bar shows JavaFX's own application menu, named
`java`, with Quit (Cmd+Q); the app's menus are in its window. Edit has Copy and Select All but no Cut, Paste or Undo, since rows
can't be edited.

### Saving

File > Save… asks for a file name and a type. It starts on **CSV, zipped**:
a zip holding the file and `NOTICE.txt`, which credits the data's sources.
Each format can be saved zipped or bare, and the next Save starts on the type
you saved last. It suggests the tab's name and the time to the minute, with
that type's extensions, for example `people-202611281430.csv.zip`,
`people-202611281430.txt.zip` (pipe) or `people-202611281430.json.zip`.

The name picks the format: `.csv`, `.psv` or `.txt` (pipe-delimited), or
`.json`, and with `.zip` after it, zipped. Type `people.csv` for the bare
file, whatever type is chosen. A name with none of these is saved in the
chosen type, with its extensions added. Files are UTF-8 with no byte-order
mark.

| Format | What's in it |
|---|---|
| CSV | A header row of column titles, then one line per row. Quoted as RFC 4180 says: a field holding a comma, a quote or a line break goes in double quotes, with its quotes doubled. CRLF line ends |
| Pipe | The same, with `\|` in place of the comma, and LF line ends |
| JSON | An array of objects, one per row, keyed by the column title in camelCase (`lastName`, `dateOfBirth`, `employerDomain`). Age is a number, dates are `YYYY-MM-DD` strings, everything else is a string |

Excel can misread non-English names in a UTF-8 CSV opened by double-click.
Data > From Text/CSV reads them correctly; Numbers, LibreOffice and Google
Sheets read them as they are.

The People tab shows a page at a time too, with the same pager below it:
sorting sorts every person, and Save writes them all.

Double-click a row on the Companies, Venues or People tab to see that record on its
own, in a dialog listing every field. The values can be selected and copied.
A company's dialog ends with **Generate [10] People**: choose how many and
press Generate, and the People tab fills with that many people who all work
there, their emails at its domain. In a person's dialog, the employer is a
link that opens that company's dialog.

Click a column header to sort by it, again to reverse it, and shift-click to
add another sort key. Names and people open sorted by last name, and
companies and venues in their seed's order.

## Settings

`src/main/resources/application.properties`, or any Spring Boot way of
setting a property, such as `--faux.fx.default-count=250` on the command line:

| Property | Default | Does |
|---|---|---|
| `faux.fx.default-count` | 100 | The count the window opens with |
| `faux.fx.max-count` | 10000 | The most rows one Generate may make |
| `faux.fx.appearance-file` | `~/.faux-person-fx/appearance.txt` | Where the Appearance choice is remembered. Empty starts in System every time. The splash screen shows before settings are read, so to move this file for the splash too, pass it as `-Dfaux.fx.appearance-file=...` in `FAUX_FX_JAVA_OPTS` |
| `faux.fx.history-file` | `~/.faux-person-fx/seed-history.txt` | Where each tab's seed history is kept between sessions. `~/` is your home folder. Set it empty (`--faux.fx.history-file=`) to keep no history on disk |

The history file is plain text, one run per line: the tab, seed, count,
region and real-companies switch. It's rewritten after every run and read
when the window opens, holds up to 20 seeds per tab, and is safe to delete.
A line it can't read is skipped. If two copies of the app run at once, the
last one to generate writes the file.

## Build and test

```bash
mvn verify
```

`ResultsTableTest`, `MainViewTest`, `AboutDialogTest` and `SplashPreloaderTest`
start the JavaFX toolkit, so they need a display. CI runs them under `xvfb`.

[SPEC.md](SPEC.md) has the design: the classes, the columns and what each test
protects.

## License

MIT. See [LICENSE](LICENSE). [NOTICE](NOTICE) lists the licenses of the
libraries and data the jars bundle, including the GeoNames data under CC BY
4.0. Both are also in each jar, at `META-INF/LICENSE` and `META-INF/NOTICE`.

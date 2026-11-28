# Releasing

A release is a GitHub release with one runnable jar per platform. Nothing
goes to Maven Central.

1. On a branch, set `<version>` in `pom.xml` to the release (no `-SNAPSHOT`),
   merge it through a pull request, and pull `main`.
2. Build the jars:

   ```bash
   ./release-jars.sh
   ```

   It runs the tests once on this machine, against the compiled classes,
   then builds `target/release/faux-person-fx-<version>-<platform>.jar` for
   `windows-x64`, `linux-x64`, `linux-aarch64`, `macos-x64` and
   `macos-aarch64` with the tests skipped, checks each holds only its own
   platform's JavaFX libraries, and writes `SHA256SUMS`. It refuses a
   `-SNAPSHOT` version.
3. Tag `main` and publish, with the jars and the checksums:

   ```bash
   git tag -a v<version> -m "faux-person-fx <version>"
   git push origin v<version>
   gh release create v<version> target/release/* --title "faux-person-fx <version>" --notes-file <notes>
   ```

4. On a branch, set `<version>` to the next `-SNAPSHOT` and merge it.

The script never starts a jar, not even the one for the platform you build
on: the tests run before the jars exist, and the checks only list what each
jar holds. Each jar carries its own platform's JavaFX native libraries, and
the app asks each OS differently whether it's in dark mode, so start each jar
on its own platform when you can. A minute is enough: Generate, File > Save a
zip, copy the seed, and View > Appearance > System. Until then, the release
notes say the jars haven't been started.

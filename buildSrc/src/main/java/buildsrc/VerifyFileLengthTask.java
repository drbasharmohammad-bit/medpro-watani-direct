package buildsrc;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * 1.2.70 C1 file-length gate, moved verbatim from the script task in
 * app/build.gradle.kts to this buildSrc task class by D-22a
 * (Wave 5) — the permanent cure recorded when the gate landed: the
 * script task's action captured script state, which Gradle's
 * configuration cache cannot serialize ("cannot serialize Gradle
 * script object" — it failed the detekt step's cache store in CI
 * run 46837040092 even when the gate itself passed), so the script
 * task had to declare notCompatibleWithConfigurationCache. As a
 * task class with declared inputs, the gate is configuration-cache
 * compatible and that declaration is gone.
 *
 * Semantics are byte-identical to the script task: the 800-line
 * soft cap for Kotlin files, the frozen counts in
 * config/file-length-baseline.txt (shrink freely, never grow), the
 * same violation line format and the same failure message. The
 * relative paths in violations are computed against the root
 * project directory, exactly as the script task computed them
 * against projectDir.parentFile.
 *
 * Wave-5 exit (D-16 closed): config/file-length-baseline.txt is
 * DELETED — every Kotlin file is at or under the cap, so the
 * freeze set is empty by fact, not by exception. The baseline
 * input is therefore optional: an absent baseline file (or an
 * unset property) means an empty freeze set and the cap stands
 * alone; when a baseline file IS present, the frozen-count
 * semantics above apply unchanged.
 *
 * 1.2.84 prep (2026-12-15): ported Kotlin -> Java, semantics
 * unchanged. The Kotlin buildSrc forced every CI job to resolve
 * the kotlin-dsl plugin chain through the Gradle Plugin Portal
 * onto repo.maven.apache.org, which rate-limits parallel jobs
 * with HTTP 429 (runs 49610205622 / 49617393412 / 49627876252 /
 * 49633150787 lost whole jobs to it). A Java buildSrc needs no
 * external plugin resolution at all — the java plugin is core —
 * so that failure class is deleted, the same cure pattern as
 * the foojay-resolver removal recorded in settings.gradle.kts.
 */
public abstract class VerifyFileLengthTask extends DefaultTask {

  /**
   * The frozen-counts file: config/file-length-baseline.txt.
   * Optional since the Wave-5 exit deleted that file: unset (or
   * pointing at a file that does not exist) = empty freeze set.
   */
  @InputFile
  @Optional
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract RegularFileProperty getBaselineFile();

  /** Kotlin sources under the app module's src/main/java tree. */
  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getMainSources();

  /** Kotlin sources under the app module's src/test/java tree. */
  @InputFiles
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract ConfigurableFileCollection getTestSources();

  /**
   * Root project directory — the base the script task used
   * (projectDir.parentFile) for the relative paths printed in
   * violations and looked up in the baseline. A path base only,
   * not a content input.
   */
  @Internal
  public abstract DirectoryProperty getRootDirectory();

  @TaskAction
  public void verifyFileLength() {
    int cap = 800;
    File baseline = null;
    if (getBaselineFile().isPresent()) {
      File candidate = getBaselineFile().get().getAsFile();
      if (candidate.isFile()) {
        baseline = candidate;
      }
    }
    Map<String, Integer> frozen = new HashMap<>();
    if (baseline != null) {
      for (String raw : readLines(baseline)) {
        String line = raw.trim();
        if (line.isEmpty() || line.startsWith("#")) {
          continue;
        }
        String[] parts = line.split("\\s+", 2);
        frozen.put(parts[1].trim(), Integer.parseInt(parts[0]));
      }
    }
    File rootDir = getRootDirectory().get().getAsFile();
    List<String> violations = new ArrayList<>();
    List<ConfigurableFileCollection> sourceSets =
        List.of(getMainSources(), getTestSources());
    for (ConfigurableFileCollection sources : sourceSets) {
      List<File> files = new ArrayList<>(sources.getFiles());
      files.sort(Comparator.comparing(f -> relativePath(rootDir, f)));
      for (File f : files) {
        String rel = relativePath(rootDir, f);
        int lines = readLines(f).size();
        Integer allowed = frozen.get(rel);
        if (lines > cap && (allowed == null || lines > allowed)) {
          violations.add(
              rel
                  + ": "
                  + lines
                  + " lines (cap "
                  + cap
                  + (allowed != null
                      ? ", frozen at " + allowed
                      : ", not in the C1 baseline")
                  + ")");
        }
      }
    }
    if (!violations.isEmpty()) {
      throw new GradleException(
          "C1 file-length gate failed — split the file:\n"
              + String.join("\n", violations));
    }
  }

  private static String relativePath(File rootDir, File file) {
    return rootDir.toPath().relativize(file.toPath()).toString();
  }

  private static List<String> readLines(File file) {
    try {
      return Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}

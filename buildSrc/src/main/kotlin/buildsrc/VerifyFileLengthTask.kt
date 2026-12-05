package buildsrc

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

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
 */
abstract class VerifyFileLengthTask : DefaultTask() {

  /**
   * The frozen-counts file: config/file-length-baseline.txt.
   * Optional since the Wave-5 exit deleted that file: unset (or
   * pointing at a file that does not exist) = empty freeze set.
   */
  @get:InputFile
  @get:Optional
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val baselineFile: RegularFileProperty

  /** Kotlin sources under the app module's src/main/java tree. */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val mainSources: ConfigurableFileCollection

  /** Kotlin sources under the app module's src/test/java tree. */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val testSources: ConfigurableFileCollection

  /**
   * Root project directory — the base the script task used
   * (projectDir.parentFile) for the relative paths printed in
   * violations and looked up in the baseline. A path base only,
   * not a content input.
   */
  @get:Internal
  abstract val rootDirectory: DirectoryProperty

  @TaskAction
  fun verifyFileLength() {
    val cap = 800
    val baseline = baselineFile.orNull?.asFile?.takeIf { it.isFile }
    val frozen = baseline?.readLines()
      ?.map { it.trim() }
      ?.filter { it.isNotEmpty() && !it.startsWith("#") }
      ?.associate { line ->
        val parts = line.split(Regex("\\s+"), limit = 2)
        parts[1].trim() to parts[0].toInt()
      } ?: emptyMap()
    val rootDir = rootDirectory.get().asFile
    val violations = mutableListOf<String>()
    listOf(mainSources, testSources).forEach { sources ->
      sources.files
        .sortedBy { it.toRelativeString(rootDir) }
        .forEach { f ->
          val rel = f.toRelativeString(rootDir)
          val lines = f.readLines().size
          val allowed = frozen[rel]
          if (lines > cap && (allowed == null || lines > allowed)) {
            violations += "$rel: $lines lines (cap $cap" +
              (allowed?.let { ", frozen at $it" } ?: ", not in the C1 baseline") + ")"
          }
        }
    }
    if (violations.isNotEmpty()) {
      throw GradleException(
        "C1 file-length gate failed — split the file:\n" +
          violations.joinToString("\n")
      )
    }
  }
}

# Making patches for Apk Repacker Revived

A **patch** is a `.zip` file that tells Apk Repacker how to change a decompiled
project: replace smali code, add or remove files, edit resources, and so on. You
build the patch once and it applies to any app that matches, so a patch is a
reusable, shareable recipe.

This page documents the patch format the app understands. It is written for
patch authors — if you can read a little smali, you can write a patch.

> **Use responsibly.** Only patch apps you own or are allowed to modify. You are
> responsible for complying with the law and with the terms of any app you change.

---

## 1. Anatomy of a patch zip

A patch is a plain zip with a **`patch.txt` at its root**, plus any files the
rules copy into the project.

```
MyPatch.zip
├── patch.txt          ← required, the script
├── Fix.smali          ← a file an [ADD_FILES] rule copies in
└── extra.zip          ← a bundle a [MERGE] rule pulls from
```

Only `patch.txt` is mandatory. Everything else is referenced by a rule, by its
path relative to `patch.txt`.

If `patch.txt` is not at the root (you zipped the folder, so it is
`MyPatch/patch.txt`), the least nested `patch.txt` is used and its folder is
treated as the root. Names written with `\` (PowerShell's `Compress-Archive`),
an upper-case `PATCH.TXT` and macOS `__MACOSX/` folders are handled too.

## 2. How `patch.txt` is read

The file is read line by line. The rules of the game:

- A **tag** looks like `[TAG]`. It starts a header field or a rule.
- A **keyword** inside a rule looks like `KEYWORD:`. **Its value is on the next
  line**, not on the same line. This is the single most common mistake — put the
  value on its own line.
- Blank lines between rules, keywords and values are ignored, and so are lines
  starting with `#` (comments). Where a value is expected, a `#` line is the
  value, e.g. a smali comment in a `MATCH:` or `REPLACE:` block.
- Leading and trailing spaces around tags, keywords and values are trimmed, so
  indentation is fine. Tags and keywords are case-sensitive: `[MATCH_REPLACE]`,
  not `[match_replace]`.
- The file is UTF-8 (a BOM is fine) with LF or CRLF line endings.
- A rule that is not closed ends where the next rule starts (the missing
  `[/RULE]` is reported). An unsupported rule is reported once and skipped. A rule
  that lacks a required value is reported and left out. A blank line in place of a
  value is an empty value, which means `false` for a `true`/`false` keyword.

```
[AUTHOR]
Jane Doe
```

Here `[AUTHOR]` is the tag and `Jane Doe` (the next line) is its value.

## 3. Header

Put these three at the top. All are optional but recommended.

| Tag | Value on next line | Meaning |
|---|---|---|
| `[MIN_ENGINE_VER]` | a number, e.g. `2` | Minimum engine version the patch needs. The current engine is version **2**. |
| `[AUTHOR]` | free text | Who wrote the patch (shown for credit). |
| `[PACKAGE]` | a package name or `*` | Which app the patch is made for. `*` (or `ALL`) means any app. For another app the log shows a note; the rules still run. |

```
[MIN_ENGINE_VER]
2
[AUTHOR]
Jane Doe
[PACKAGE]
*
```

## 4. Rules

Every rule opens with `[RULE_NAME]` and closes with `[/RULE_NAME]`. Rules run
**top to bottom**. Any rule may carry an optional label so other rules can refer
to it:

```
NAME:
my_label
```

### Paths and targets

Many rules take a `TARGET:`. A target can be:

- **An exact path** relative to the project root, e.g. `AndroidManifest.xml` or
  `smali/com/example/A.smali`.
- **A wildcard**, where `*` matches any run of characters, e.g. `smali*/*.smali`
  matches every `.smali` file in every `smali` / `smali_classesN` folder. This is
  the usual way to scan all code.
- **A component selector**, resolved from the app's manifest to the matching
  smali file(s):
  - `[APPLICATION]` – the `<application>` class
  - `[ACTIVITIES]` – every activity
  - `[LAUNCHER_ACTIVITIES]` – every launcher activity (MAIN + LAUNCHER intent filter)

  An `<activity-alias>` stands for its `android:targetActivity`. Selectors are
  resolved when the patch is read, so `[LAUNCHER_ACTIVITIES]` is the app's
  launcher before the patch changes the manifest.
  A TARGET with a `${VAR}` in it is resolved when its rule runs, so it can use a
  value an earlier `[MATCH_ASSIGN]` captured.

You can combine selectors, e.g. `[ACTIVITIES][LAUNCHER_ACTIVITIES]`.

Files are visited from the top of the project down, a folder's own files before
those in its subfolders, and the smali folders in the order `smali`,
`smali_classes2`, `smali_classes3`, … "The first matching file" means the first in
that order.

A path that leads out of the project (`../…`) is refused, and wildcards don't
follow links.

### Variables

A `MATCH_ASSIGN` rule can capture text into a variable. Later rules expand it with
`${NAME}` in `MATCH:`, `REPLACE:`, `ASSIGN:`, `PARAM:`, `SOURCE:` and `TARGET:`, but
not in `NAME:` and `GOTO:`. Regex capture groups are available as `${GROUP1}`,
`${GROUP2}`, … inside `REPLACE:` and `ASSIGN:` values.

A variable is expanded when the rule that uses it runs. Variables last for one run
of the Patcher, so a patch can use what an earlier patch of the same run assigned.

---

### `[MATCH_REPLACE]` — the workhorse

Find text in the target file(s) and replace it.

| Keyword | Value | Notes |
|---|---|---|
| `TARGET:` | path / wildcard / selector | required |
| `REGEX:` | `true` or `false` | `true` = `MATCH` is a Java regex |
| `DOTALL:` | `true` or `false` | optional; makes `.` match newlines in regex mode |
| `MATCH:` | one or more lines | the text/pattern to find (ends at the next keyword) |
| `REPLACE:` | one or more lines | what to put in its place (may be empty to delete) |

Regex example — redirect a device-id call:

```
[MATCH_REPLACE]
TARGET:
smali*/*.smali
MATCH:
    invoke-virtual \{([pv]\d+)\}, Landroid/telephony/TelephonyManager;->getDeviceId\(\)Ljava/lang/String;
REGEX:
true
REPLACE:
invoke-static {}, Lcom/example/Ids;->id()Ljava/lang/String;
[/MATCH_REPLACE]
```

Notes:
- In regex mode, special characters in `MATCH` must be escaped (`\{`, `\(`, `\.`
  …). `${GROUP1}` in `REPLACE` is the first captured group.
- To **delete** matched text, leave `REPLACE:` empty.
- In regex mode only the first non-blank line of `MATCH` is the pattern; write
  line breaks as `\n`. `REPLACE` is used exactly as written, blank lines included.
- In plain mode (`REGEX: false`), `MATCH` is compared line by line with
  surrounding whitespace trimmed, so a multi-line block matches regardless of
  indentation. Blank lines are skipped, in `MATCH` and in the file. The matched
  lines are replaced; the rest of the file is left exactly as it was.

### `[MATCH_ASSIGN]` — capture a value into a variable

Runs a regex (`REGEX:` must be `true`) on the first matching file and stores
capture groups into variables.

```
[MATCH_ASSIGN]
TARGET:
    [LAUNCHER_ACTIVITIES]
MATCH:
\.class (public final|public) (.+)
REGEX:
true
ASSIGN:
    MAIN_CLASS=${GROUP2}
[/MATCH_ASSIGN]
```

Afterwards `${MAIN_CLASS}` can be used in later rules.

### `[MATCH_GOTO]` — conditional jump

If the target matches, jump to the rule whose `NAME:` equals `GOTO:`; otherwise continue with the
next rule. Keywords: `TARGET:`, `MATCH:`, `REGEX:`, `DOTALL:`, `GOTO:`. A patch that jumps in a loop is
stopped after 100,000 executed rules.

### `[GOTO]` — unconditional jump

Jump to the named rule.

```
[GOTO]
GOTO:
my_label
[/GOTO]
```

### `[ADD_FILES]` — copy a file into the project

| Keyword | Value |
|---|---|
| `SOURCE:` | a path inside the patch zip |
| `TARGET:` | where to write it in the project |
| `EXTRACT:` | `true` to treat `SOURCE` as a nested zip and unpack it into the project root. `TARGET:` is still required, but its value is not used |

```
[ADD_FILES]
SOURCE:
Fix.smali
TARGET:
smali/com/example/Fix.smali
[/ADD_FILES]
```

### `[REMOVE_FILES]` — delete files or folders

List one path per line under `TARGET:`. A folder is deleted with everything in it.
Wildcards and selectors don't work here.

```
[REMOVE_FILES]
TARGET:
smali/com/example/Splash.smali
res/drawable/splash.png
[/REMOVE_FILES]
```

### `[MERGE]` — merge a resource/smali bundle

`SOURCE:` is a zip inside the patch. Its files are copied into the project; the entries of its
`res/values/public.xml` get new IDs after the project's highest ID of the same type, and its other
`res/values*/` files are merged into the project's files of the same name. A resource the project
already has, with the same type and name, keeps the project's ID and value; the bundle's is left out. References to the renumbered IDs in
the bundle's smali files are updated too; other files are copied as they are.

Both the project and the bundle need a `res/values/public.xml`. Without one nothing is merged.

### `[SIGNATURE_REVISE]` — fill signature placeholders

For a target smali file, substitutes `%PACKAGE_NAME%` and `%RSA_DATA%` with the
project's values. Used by signature-verification patches. `TARGET:` may be repeated
for several files.

### `[EXECUTE_DEX]` — run code shipped in the patch

Loads a `.dex` from the patch and calls one method. Only use patches from
authors you trust — this runs real code with the app's permissions. Keep the code in the patch
self-contained: classes of the app itself are optimised away in release builds, so don't call them.

| Keyword | Value |
|---|---|
| `SCRIPT:` | the `.dex` file inside the patch |
| `MAIN_CLASS:` | fully-qualified class to load |
| `ENTRANCE:` | method name to call |
| `PARAM:` | one or more lines passed as a string argument |
| `SMALI_NEEDED:` | `true` if the project must be decompiled to smali first |
| `INTERFACE_VERSION:` | must be `1` |

The entrance method is called as
`entrance(apkPath, patchZipPath, projectPath, param)`.

### `[DUMMY]`

Does nothing. Handy as a `GOTO` landing spot.

---

## 5. A complete example

Hide mock locations in any app:

```
[MIN_ENGINE_VER]
2
[AUTHOR]
Jane Doe
[PACKAGE]
*

[MATCH_REPLACE]
TARGET:
smali*/*.smali
MATCH:
invoke-virtual \{([pv]\d+)\}, Landroid/location/Location;->isFromMockProvider\(\)Z\n\n    move-result ([pv]\d+)
REGEX:
true
REPLACE:
invoke-virtual {${GROUP1}}, Landroid/location/Location;->isFromMockProvider()Z
const/4 ${GROUP2}, 0x0
[/MATCH_REPLACE]
```

## 6. Applying a patch

1. Decompile the app in Apk Repacker (to smali if the patch edits code).
2. Open the project, tap **Patcher**.
3. Add one or more `.zip` patches, then **Apply**.
4. Watch the log. When all rules are applied, rebuild and sign.

## 7. Tips and gotchas

- **Values go on the next line**, never after the `KEYWORD:` on the same line.
- Scanning `smali*/*.smali` touches every code file, so prefer a narrow
  `TARGET:` when you know the file.
- Test regexes against a real smali dump; smali formatting (register names,
  blank lines) matters.
- Keep a patch focused. Several small rules are easier to debug than one giant
  one.
- A `MIN_ENGINE_VER` higher than the installed engine (currently 2) stops the patch with an error, so set
  it to the lowest version your rules actually need.

# Third-party components and their licenses

This folder is the record of every third-party component in Apk Repacker Revived and in this
repository, with the complete text of each license and notice that applies to it.

| Path | What it holds |
|---|---|
| `components.json` | The catalog: one entry per component (see below), plus the app's own copyright and license (`project`). |
| `licenses/` | Complete, unmodified license texts. Shared texts are named by their SPDX id (`Apache-2.0.txt`); a project's own license file, which carries its copyright line, is `<component>-<SPDX id>.txt`. |
| `notices/` | NOTICE and attribution files that components ship, unmodified. |
| `sources/` | Source code of prebuilt components that are not available as a Maven sources jar and whose license requires the source to be offered. |

Nothing here is a summary: every file in `licenses/` and `notices/` is the original text, taken from
the component's release, its Maven artifact, or the license steward's official copy.

## Where the notices go

- **In the app**: About > Licenses & legal notices. The build turns this folder into
  `assets/third_party/` (task `generate<Variant>ThirdPartyNotices` in `app/build.gradle`). Every
  component is listed with its version, copyright lines and license, and each license has its own
  **Show Full License** button that opens the full text.
- **On every GitHub release**: `…-THIRD_PARTY_NOTICES.txt` (all notices and full license texts in
  one file) and `…-third-party-sources.zip` (the source code of the third-party components in the
  APK), next to the APK and the app's own source code archives.
- **In the source code**: this folder, the root [`LICENSE.md`](../LICENSE.md) and [`NOTICE.md`](../NOTICE.md).

## The build checks it

The notices task fails the build when the APK would contain something this catalog does not cover:

- a Maven module of the variant's runtime classpath (direct or transitive) or of the core library
  desugaring configuration, matched by `modules`;
- a jar in `app/libs/` or a prebuilt native library in `app/src/main/jniLibs/`, matched by `files`;
- an entry whose license or notice file is missing, or whose `files` pattern matches nothing.

Versions of Maven components are taken from the resolved dependency graph, so the app always shows
the version that is actually packaged.

Source code copied from other projects can't be detected automatically: when you copy code in, add
or extend an entry of kind `source`, keep the original copyright and license header in each file,
and add a short notice naming the project, its license and how you changed the file (see any file
with an "Apk Repacker Revived third-party notice" header).

The Rust standard library compiled into `libpatchscan.so` is described for the Rust release pinned
in `native/patchscan/rust-toolchain.toml`; update the `rust-std*` entries when you change it.

## Entry format

```json
{
  "id": "guava",
  "name": "Guava",
  "version": null,
  "kind": "library",
  "inApp": true,
  "modules": ["com.google.guava:guava", "com.google.guava:failureaccess"],
  "files": [],
  "url": "https://github.com/google/guava",
  "sourceUrl": "https://github.com/google/guava/tree/v33.7.2",
  "copyright": ["Copyright (C) The Guava Authors"],
  "licenses": [{ "spdx": "Apache-2.0", "name": "Apache License 2.0", "file": "licenses/Apache-2.0.txt", "textSource": "https://www.apache.org/licenses/LICENSE-2.0.txt" }],
  "licenseNote": null,
  "notices": [],
  "modified": null,
  "obligations": null,
  "evidence": "guava-parent POM <licenses>; LICENSE in the repository"
}
```

| Field | Meaning |
|---|---|
| `kind` | `library` (Maven module or prebuilt jar), `source` (code copied into this repository), `native` (binaries and the code compiled into them), `asset` (icons, fonts, images, data), `toolchain` (code the build tools add, such as the desugared JDK library and the Rust standard library). |
| `inApp` | `false` for material that is only in the repository and not in the APK. Such entries are not shown in the app. |
| `modules` | Maven `group:artifact` coordinates (no version); `*` matches within one part. |
| `files` | Repository paths of jars, binaries, copied sources and assets; `*` matches within a folder, `**` across folders. |
| `copyright` | The authors' copyright lines, as they wrote them. |
| `licenses` | Every license that applies. A dual-licensed component lists each one, with `licenseNote` saying how they combine. |
| `notices` | NOTICE or attribution files the component ships (Apache License 2.0, section 4(d)), as `{ "name", "file" }`. Each gets a **Show Notice** button. |
| `crates` | Rust crates (crates.io names) compiled into `libpatchscan.so`. Not checked by the build: when `native/patchscan/Cargo.lock` changes, update these entries. |
| `sourceArchives` | Upstream source archives (`url`, `file`, optional `sha256`, `what`) that the release's third-party source archive downloads, for components with no Maven sources jar, such as the desugared JDK library and aapt2. |
| `modified` | For copies in this repository: how they differ from the original (Apache License 2.0, section 4(b); GPL-3.0, section 5(a)). |
| `obligations` | Anything beyond keeping the license and copyright notices, such as offering source code. |
| `evidence` | How the license was determined. Not shown in the app. |

## Adding a dependency

1. Add the dependency and run `./gradlew :app:generateDebugThirdPartyNotices -PskipRust=true`.
   The task lists every module that has no entry yet.
2. Add an entry (or add the module to an existing entry of the same project). Copy the project's own
   LICENSE file into `licenses/` when it contains a copyright line (BSD, MIT, ISC…), and any NOTICE
   file into `notices/`, without changing them.
3. If the license is copyleft (GPL, LGPL, MPL, EPL…), make sure its source code is in the release's
   third-party sources archive: a Maven sources jar is collected automatically; otherwise add a
   pinned `sourceArchives` download, or put the source into `sources/`.

When you update Guava, also update `guava-public-suffix-list`: Guava contains a snapshot of the Public
Suffix List (MPL-2.0), and the release has to offer exactly that snapshot. Its `evidence` says how the
matching commit was found.

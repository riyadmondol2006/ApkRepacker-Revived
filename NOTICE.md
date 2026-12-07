# Notices

## Apk Repacker Revived

Copyright (C) 2024-2026 riyadmondol2006 (Riyad M.)<br>
Based on ApkRepacker, Copyright (C) 2020-2021 MrIkso (Mr Ikso) and contributors, including
Phoenix-626 (Phoenix.Ltd)

This program is free software: you can redistribute it and/or modify it under the terms of the GNU
General Public License version 3 as published by the Free Software Foundation.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
General Public License for more details.

You should have received a copy of the GNU General Public License along with this program
([LICENSE.md](LICENSE.md)). If not, see <https://www.gnu.org/licenses/>.

### Modified version

Apk Repacker Revived is a modified version of
[ApkRepacker](https://github.com/MrIkso/ApkRepacker) by MrIkso, starting from its commit `e2e0496`
of 10 February 2021. riyadmondol2006 has modified it since 11 June 2024 and largely rewrote it in
2026 (Kotlin, apktool 3, a new Material 3 interface, background jobs, a native patch scanner and
more). Every change is recorded in the git history of this repository.

## Third-party components

The app and this repository contain software, code, icons and data by other authors, each under its
own license. [`third_party/`](third_party/README.md) lists every one of them with its copyright
notices, and holds the complete text of every license and NOTICE file that applies:

- `third_party/components.json`: the list, with the version, origin, copyright, license and any
  changes made here, for each component;
- `third_party/licenses/` and `third_party/notices/`: the license and notice texts, unmodified;
- `third_party/sources/`: source code of prebuilt components that is not published elsewhere as a
  sources jar.

The same notices are in the app under **About > Licenses & legal notices**, where each license has
a **Show Full License** button. Source files copied from other projects keep their original
headers and carry a short notice naming the project, its license and how the file was changed.

## Source code

The complete source code of each released version is published with it: the **Source code**
archives of the GitHub release (the tagged commit), and `…-third-party-sources.zip`, which holds the
source code of the third-party components in the APK, including every component under the GPL,
LGPL or MPL. See [docs/RELEASING.md](docs/RELEASING.md).

To build the app yourself, see "Build from source" in [README.md](README.md). A build you make is
signed with your own key, so Android installs it as a different app signer: uninstall the release
version first, or change the `applicationId` in `app/build.gradle` to install both side by side.

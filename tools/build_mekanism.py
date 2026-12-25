#!/usr/bin/env python3
"""Builds Mekanism from source into .mekanism/maven, where our Gradle build looks for it.

Mekanism is a required dependency, and we use a build of our own: when we began, nothing was published for Minecraft 26.x
(DESIGN.md 6.3, OD-41). This script builds the commit that gradle.properties pins (mekanism_commit). Run it once after cloning
the project, and again whenever that line changes:

    python3 tools/build_mekanism.py

It needs git and Java 25, downloads about 1 GB the first time and takes a few minutes. The source is deleted again
afterwards; --keep-source leaves it in .mekanism/source, for looking things up.

The commit becomes part of Mekanism's version ("10.8.0-5839cd90"). Our mod accepts exactly that version, so a server
and a client with different builds notice it at the start instead of misunderstanding each other.
"""

import argparse
import os
import pathlib
import shutil
import subprocess
import sys

PROJECT = pathlib.Path(__file__).resolve().parent.parent
REPOSITORY = "https://github.com/mekanism/Mekanism.git"


def read_properties(path):
    properties = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            properties[key.strip()] = value.strip()
    return properties


def run(command, folder, **options):
    print("$", " ".join(str(part) for part in command), flush=True)
    subprocess.run(command, cwd=folder, check=True, **options)


def fetch_source(commit, folder):
    if not (folder / ".git").is_dir():
        folder.mkdir(parents=True, exist_ok=True)
        run(["git", "init", "--quiet"], folder)
        run(["git", "remote", "add", "origin", REPOSITORY], folder)
    run(["git", "fetch", "--quiet", "--depth", "1", "origin", commit], folder)
    run(["git", "checkout", "--quiet", "--force", commit], folder)


def build(folder, version, maven):
    wrapper = folder / ("gradlew.bat" if os.name == "nt" else "gradlew")
    environment = dict(os.environ)
    # Would become part of the file names instead of "homebaked".
    environment.pop("BUILD_NUMBER", None)
    environment.pop("MAVEN_ARTIFACT", None)
    run([str(wrapper), "--no-daemon", "--console=plain", f"-Pmod_version={version}", f"-Dmaven.repo.local={maven}",
         "publishToMavenLocal"], folder, env=environment)


def main():
    parser = argparse.ArgumentParser(description="Builds the pinned commit of Mekanism into .mekanism/maven.")
    parser.add_argument("--keep-source", action="store_true", help="keep the source code in .mekanism/source")
    parser.add_argument("--force", action="store_true", help="build again, even if the files are already there")
    arguments = parser.parse_args()

    properties = read_properties(PROJECT / "gradle.properties")
    commit = properties["mekanism_commit"]
    version = f"{properties['mekanism_version']}-{commit[:8]}"
    artifact = f"{properties['minecraft_version']}-{version}.homebaked"

    maven = PROJECT / ".mekanism" / "maven"
    source = PROJECT / ".mekanism" / "source"
    target = maven / "mekanism" / "Mekanism" / artifact
    wanted = [target / f"Mekanism-{artifact}{suffix}.jar" for suffix in ("", "-api", "-generators", "-sources")]
    if not arguments.force and all(path.is_file() for path in wanted):
        print(f"Mekanism {version} is already built: {target}")
        return

    fetch_source(commit, source)
    build(source, version, maven)
    missing = [path.name for path in wanted if not path.is_file()]
    if missing:
        sys.exit(f"The build finished, but these files are missing in {target}: {', '.join(missing)}")
    if not arguments.keep_source:
        shutil.rmtree(source, ignore_errors=True)
    print(f"Mekanism {version} is ready: {target}")


if __name__ == "__main__":
    main()

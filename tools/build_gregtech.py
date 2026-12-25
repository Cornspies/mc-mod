#!/usr/bin/env python3
"""Builds GregTech from source into .gregtech/maven, where our Gradle build looks for it.

GregTech is a required dependency, but nobody publishes a build of it for Minecraft 26.x. We use our own port, which
consists of three git repositories next to each other: Registrate, ModularUI-Modern and GregTech-Modern. This script
builds the commits that gradle.properties pins (gregtech_commit and the two of its libraries). Run it once after cloning
the project, and again whenever one of those lines changes:

    python3 tools/build_gregtech.py

The port isn't on the internet, so the script takes it from the folder next to our project (gregtech_source in
gradle.properties). If it is somewhere else, name the folder, or the address the three repositories have in common:

    python3 tools/build_gregtech.py --from /somewhere/GTCEu-26.3
    GREGTECH_SOURCE=https://example.com/me python3 tools/build_gregtech.py

It only reads from there. It needs git and Java 25 and takes a few minutes. The copy of the source is deleted again
afterwards; --keep-source leaves it in .gregtech/source, for looking things up.

The commit becomes part of GregTech's version ("8.0.0-bf968a2d"). Our mod accepts exactly that version, so a server and
a client with different builds notice it at the start instead of misunderstanding each other.
"""

import argparse
import os
import pathlib
import shutil
import subprocess
import sys

PROJECT = pathlib.Path(__file__).resolve().parent.parent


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


def address_of(source, name):
    if "://" in source or source.startswith("git@"):
        return f"{source.rstrip('/')}/{name}.git"
    folder = (PROJECT / pathlib.Path(source).expanduser()).resolve() / name
    if not folder.is_dir():
        sys.exit(f"There is no {folder}. Say where GregTech's three repositories are: --from <folder or address>")
    # As an address, so that git copies only the one commit instead of the whole history.
    return folder.as_uri()


def fetch_source(address, commit, folder):
    if not (folder / ".git").is_dir():
        folder.mkdir(parents=True, exist_ok=True)
        run(["git", "init", "--quiet"], folder)
    run(["git", "fetch", "--quiet", "--depth", "1", address, commit], folder)
    run(["git", "checkout", "--quiet", "--force", commit], folder)


def publish(folder, maven, *properties):
    wrapper = folder / ("gradlew.bat" if os.name == "nt" else "gradlew")
    environment = dict(os.environ)
    # Would change the version number.
    environment.pop("SNAPSHOT", None)
    environment.pop("VERSION_SUFFIX", None)
    run([str(wrapper), "--no-daemon", "--console=plain", f"-Dmaven.repo.local={maven}", *properties,
         "publishToMavenLocal"], folder, env=environment)


def main():
    parser = argparse.ArgumentParser(description="Builds the pinned commit of GregTech into .gregtech/maven.")
    parser.add_argument("--from", dest="source", help="the folder or address with GregTech's three repositories")
    parser.add_argument("--keep-source", action="store_true", help="keep the source code in .gregtech/source")
    parser.add_argument("--force", action="store_true", help="build again, even if the files are already there")
    arguments = parser.parse_args()

    properties = read_properties(PROJECT / "gradle.properties")
    minecraft = properties["minecraft_version"]
    commit = properties["gregtech_commit"]
    version = f"{properties['gregtech_version']}-{commit[:8]}"
    source = arguments.source or os.environ.get("GREGTECH_SOURCE") or properties["gregtech_source"]

    maven = PROJECT / ".gregtech" / "maven"
    copy = PROJECT / ".gregtech" / "source"
    target = maven / "com" / "gregtechceu" / "gtceu" / f"gtceu-{minecraft}" / version
    wanted = [target / f"gtceu-{minecraft}-{version}{suffix}.jar" for suffix in ("", "-sources")]
    if not arguments.force and all(path.is_file() for path in wanted):
        print(f"GregTech {version} is already built: {target}")
        return

    # In this order: each one finds those before it in the Maven folder. The version of Registrate has to be given, or
    # it is named after its latest tag and the other two don't find it.
    steps = [
        ("Registrate", properties["registrate_commit"], [f"-Pfixed_version={properties['registrate_version']}"]),
        ("ModularUI-Modern", properties["modularui_commit"], []),
        ("GregTech-Modern", commit, [f"-Pmod_version={version}"]),
    ]
    for name, pinned, _ in steps:
        fetch_source(address_of(source, name), pinned, copy / name)
    for name, _, options in steps:
        publish(copy / name, maven, *options)

    missing = [path.name for path in wanted if not path.is_file()]
    if missing:
        sys.exit(f"The build finished, but these files are missing in {target}: {', '.join(missing)}")
    if not arguments.keep_source:
        shutil.rmtree(copy, ignore_errors=True)
    print(f"GregTech {version} is ready: {target}")


if __name__ == "__main__":
    main()

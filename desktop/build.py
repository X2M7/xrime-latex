"""Build and test the portable JAR with Python 3.9+ and JDK 17+."""
from pathlib import Path
from subprocess import run
from zipfile import ZipFile, ZIP_DEFLATED
import os
import shutil

root = Path(__file__).resolve().parent
os.chdir(root)
core = Path("../app/src/main/java/com/x2m7/xrime/latex")
package = "com.x2m7.xrime.latex."
classes = Path("build/classes")
classes.mkdir(parents=True, exist_ok=True)
sources = [core / (name + ".java") for name in ("RenderRequest", "RenderFormat", "RenderResponse")]
run(["javac", "--release", "17", "-encoding", "UTF-8", "-d", classes,
     *sources, "Launcher.java", "AdaptiveWindow.java", "Desktop.java"], check=True)
jar = Path("build/xrime-latex.jar")
run(["jar", "--create", "--file", jar, "--main-class", package + "Desktop",
     "-C", classes, "."], check=True)
run(["javac", "--release", "17", "-encoding", "UTF-8", "-cp", jar,
     "-d", "build/tests", "DesktopTest.java"], check=True)
run(["java", "-Djava.awt.headless=true", "-cp", str(jar) + os.pathsep + "build/tests",
     package + "DesktopTest"], check=True)
if shutil.which("lua"):
    run(["lua", "test.lua"], check=True)
else:
    print("Lua tests skipped (lua missing)")
with ZipFile("build/xrime-latex-desktop.zip", "w", ZIP_DEFLATED) as bundle:
    bundle.write(jar, jar.name)
    for file in ("lua/xrime_latex.lua", "schema.example.yaml", "README.md",
                 "linux/xrime-latex.path", "linux/xrime-latex.service",
                 "linux/xrime-latex.desktop.in"):
        bundle.write(file)

#!/bin/bash
set -e

# Configuration
JDK_BIN="/home/andrew/.antigravity/extensions/redhat.java-1.54.0-linux-x64/jre/21.0.10-linux-x86_64/bin"
SH3D_JAR="/usr/share/sweethome3d/sweethome3d.jar"
PLUGINS_DIR="$HOME/.eteks/sweethome3d/plugins"
PLUGIN_NAME="TakeoffEstimatorPlugin.sh3p"

echo "=== 1. Cleaning and preparing build environment ==="
rm -rf build
mkdir -p build/classes

echo "=== 2. Compiling Java Source Files ==="
$JDK_BIN/javac -cp "$SH3D_JAR" -d build/classes src/com/eteks/sweethome3d/plugin/takeoffestimator/*.java

echo "=== 3. Packaging Application Properties ==="
mkdir -p build/classes/com/eteks/sweethome3d/plugin/takeoffestimator
cp src/com/eteks/sweethome3d/plugin/takeoffestimator/ApplicationPlugin.properties build/classes/com/eteks/sweethome3d/plugin/takeoffestimator/

echo "=== 4. Packaging Plugin into $PLUGIN_NAME ==="
cd build/classes
$JDK_BIN/jar cvf ../../$PLUGIN_NAME .
cd ../../

echo "=== 5. Installing Plugin to Sweet Home 3D plugins directory ==="
mkdir -p "$PLUGINS_DIR"
cp $PLUGIN_NAME "$PLUGINS_DIR/"
echo "Plugin successfully installed to: $PLUGINS_DIR/$PLUGIN_NAME"

echo "=== 6. Launching Sweet Home 3D ==="
sweethome3d &
echo "Sweet Home 3D launched in the background. Check the 'Tools' menu for 'Takeoff & Cost Estimator...'"

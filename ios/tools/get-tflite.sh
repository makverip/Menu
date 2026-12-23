#!/usr/bin/env bash
# Downloads TensorFlow Lite for iOS (Google's release, the one CocoaPods installs) into ios/vendor.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -d vendor/TensorFlowLiteC.xcframework ] && exit 0
version=2.17.0
url=https://dl.google.com/tflite-release/ios/prod/tensorflow/lite/release/ios/release/32/20240729-115310/TensorFlowLiteC/$version/0c10b3543e01f547/TensorFlowLiteC-$version.tar.gz
sha=9667b476015f136e5b332ce040e12822c4ac6d5c58947882ddc809cdff0fb99e
mkdir -p vendor
curl -fsSL --retry 3 -o vendor/tflite.tgz "$url"
echo "$sha  vendor/tflite.tgz" | shasum -a 256 -c -
tar xzf vendor/tflite.tgz -C vendor --strip-components=2 "TensorFlowLiteC-$version/Frameworks/TensorFlowLiteC.xcframework"
rm vendor/tflite.tgz

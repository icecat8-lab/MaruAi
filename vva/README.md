# VVA (embedded copy)

This folder is a copy of the VVA framework (https://github.com/icecat8-lab/VVA, version in `core/include/vva/version.h`)
built together with the app: Gradle module `:vva-android` (see `settings.gradle`).
The GPU kernels (`core/src/gpu/spirv_data.h`) are generated in CI by `tools/gen_spirv.py` and are not committed.
Tests, the Python converter and the docs stay in the VVA repository.

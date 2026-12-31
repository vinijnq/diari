cmake_minimum_required(VERSION 3.22.1)
project(diari_tinyasr LANGUAGES C)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(rust_target aarch64-linux-android)
elseif(ANDROID_ABI STREQUAL "x86_64")
    set(rust_target x86_64-linux-android)
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    set(rust_target armv7-linux-androideabi)
elseif(ANDROID_ABI STREQUAL "x86")
    set(rust_target i686-linux-android)
else()
    message(FATAL_ERROR "Unknown Android ABI: ${ANDROID_ABI}")
endif()

find_program(CARGO_EXECUTABLE cargo
    HINTS "$ENV{CARGO_HOME}/bin" "$ENV{HOME}/.cargo/bin" "$ENV{USERPROFILE}/.cargo/bin" REQUIRED)

# Fetch only the pinned C API and Rust sources. The large weights are downloaded in-app on request.
if(NOT DEFINED DIARI_TINYASR_CACHE)
    set(DIARI_TINYASR_CACHE "${CMAKE_CURRENT_BINARY_DIR}/upstream")
endif()
set(tinyasr_revision c2e03f26442ab2e4b9e14c3919a85eede2f86d84)
set(tinyasr_source "${DIARI_TINYASR_CACHE}/${tinyasr_revision}")
file(MAKE_DIRECTORY "${DIARI_TINYASR_CACHE}")
file(LOCK "${DIARI_TINYASR_CACHE}/fetch.lock" TIMEOUT 180)
if(NOT EXISTS "${tinyasr_source}/.ready")
    find_package(Git REQUIRED)
    file(REMOVE_RECURSE "${tinyasr_source}")
    execute_process(COMMAND "${GIT_EXECUTABLE}" init --quiet "${tinyasr_source}" COMMAND_ERROR_IS_FATAL ANY)
    execute_process(COMMAND "${GIT_EXECUTABLE}" -C "${tinyasr_source}" remote add origin
        https://github.com/dkaraush/tinyasr.git COMMAND_ERROR_IS_FATAL ANY)
    execute_process(COMMAND "${GIT_EXECUTABLE}" -C "${tinyasr_source}" sparse-checkout set --no-cone
        /Cargo.toml /README.md /LICENSE /include/ /src/ COMMAND_ERROR_IS_FATAL ANY)
    execute_process(COMMAND "${GIT_EXECUTABLE}" -C "${tinyasr_source}" fetch --quiet --depth=1
        --filter=blob:none origin "${tinyasr_revision}" COMMAND_ERROR_IS_FATAL ANY)
    execute_process(COMMAND "${GIT_EXECUTABLE}" -C "${tinyasr_source}" checkout --quiet --detach FETCH_HEAD
        COMMAND_ERROR_IS_FATAL ANY)
    file(WRITE "${tinyasr_source}/.ready" "${tinyasr_revision}")
endif()
file(LOCK "${DIARI_TINYASR_CACHE}/fetch.lock" RELEASE)

set(cargo_dir "${CMAKE_CURRENT_BINARY_DIR}/rust")
set(cargo_env "CARGO_TARGET_DIR=${cargo_dir}")
if(ANDROID_ABI STREQUAL "armeabi-v7a")
    # Rust's ARMv7 target doesn't enable NEON by default. It is standard on Android
    # ARMv7 devices at our minSdk; TinyASR's 32-bit ARM kernels use it.
    list(APPEND cargo_env "CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_RUSTFLAGS=-Ctarget-feature=+neon")
endif()
set(tinyasr_lib "${cargo_dir}/${rust_target}/release/libtinyasr.a")
add_custom_command(
    OUTPUT "${tinyasr_lib}"
    COMMAND "${CMAKE_COMMAND}" -E env ${cargo_env} "${CARGO_EXECUTABLE}"
        build --offline --release --manifest-path "${tinyasr_source}/Cargo.toml" --target "${rust_target}" --features c-api
    WORKING_DIRECTORY "${CMAKE_CURRENT_SOURCE_DIR}"
    DEPENDS "${tinyasr_source}/.ready" "${CMAKE_CURRENT_LIST_FILE}" "${CMAKE_CURRENT_SOURCE_DIR}/../../../../rust-toolchain.toml"
    VERBATIM
)
add_custom_target(build_tinyasr DEPENDS "${tinyasr_lib}")
add_library(diari_tinyasr SHARED tinyasr_bridge.c)
add_dependencies(diari_tinyasr build_tinyasr)
target_include_directories(diari_tinyasr PRIVATE "${tinyasr_source}/include")
target_link_libraries(diari_tinyasr PRIVATE "${tinyasr_lib}" log dl m)

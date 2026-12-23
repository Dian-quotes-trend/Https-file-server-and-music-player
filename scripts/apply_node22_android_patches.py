#!/usr/bin/env python3
"""
Apply Node.js Android arm64 cross-compilation fixes backported from upstream PRs:
  - PR #65772: Separate Android target compilers from Linux host compilers in android_configure.py
  - PR #65773: Compile Android NDK cpu-features.c implementation as part of zlib
  - PR #65774: Select V8 POSIX and host simulator trap-handler sources on OS=="android"
               while keeping V8_TRAP_HANDLER_SUPPORTED disabled for Android target builds.

Reference issue: https://github.com/nodejs/node/issues/65771
Target source:   Node.js v22.14.0 (LTS)

Exits non-zero if any expected source pattern is missing so broken patch
compatibility fails loudly before a long compilation begins.
"""
import os
import sys


def read_file(path: str) -> str:
    with open(path, "r", encoding="utf-8") as f:
        return f.read()


def write_file(path: str, content: str) -> None:
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)


def replace_exact(path: str, old: str, new: str, label: str) -> None:
    src = read_file(path)
    if new in src:
        print(f"[skip] {label} already applied in {path}")
        return
    if old not in src:
        raise RuntimeError(f"[FAIL] {label}: expected pattern not found in {path}")
    write_file(path, src.replace(old, new, 1))
    print(f"[ok]   {label} applied to {path}")


def apply_pr_65772(root: str) -> None:
    """PR #65772: separate host and target compilers & forward extra configure flags."""
    path = os.path.join(root, "android_configure.py")
    src = read_file(path)

    if "CC_target" in src and "subprocess.run" in src:
        print(f"[skip] PR #65772 already applied in {path}")
        return

    replace_exact(
        path,
        "import os\n",
        "import os\nimport shutil\nimport subprocess\n",
        "PR #65772 imports",
    )
    replace_exact(
        path,
        'if len(sys.argv) != 4:\n    print("Usage: ./android-configure [patch] <path to the Android NDK> <Android SDK version> <target architecture>")\n    sys.exit(1)',
        'if len(sys.argv) < 4:\n    print("Usage: ./android-configure [patch] <path to the Android NDK> <Android SDK version> <target architecture> [configure options...]")\n    sys.exit(1)',
        "PR #65772 arg count",
    )
    replace_exact(
        path,
        "arch = sys.argv[3]\n",
        "arch = sys.argv[3]\nconfigure_options = sys.argv[4:]\n",
        "PR #65772 configure_options",
    )
    replace_exact(
        path,
        'os.environ[\'CC\'] = toolchain_path + "/bin/" + TOOLCHAIN_PREFIX + android_sdk_version + "-" +  "clang"\nos.environ[\'CXX\'] = toolchain_path + "/bin/" + TOOLCHAIN_PREFIX + android_sdk_version + "-" + "clang++"',
        (
            'target_cc = os.path.join(toolchain_path, "bin", TOOLCHAIN_PREFIX + android_sdk_version + "-clang")\n'
            'target_cxx = os.path.join(toolchain_path, "bin", TOOLCHAIN_PREFIX + android_sdk_version + "-clang++")\n'
            '\n'
            '# configure.py uses CC/CXX for compiler detection, while GYP uses the\n'
            '# toolset-specific variables when generating host and target rules.\n'
            "os.environ['CC_target'] = os.environ.get('CC_target') or os.environ.get('CC') or target_cc\n"
            "os.environ['CXX_target'] = os.environ.get('CXX_target') or os.environ.get('CXX') or target_cxx\n"
            "os.environ['CC'] = os.environ['CC_target']\n"
            "os.environ['CXX'] = os.environ['CXX_target']\n"
            '\n'
            "host_cc_name = 'cc' if platform.system() == 'Darwin' else 'gcc'\n"
            "host_cxx_name = 'c++' if platform.system() == 'Darwin' else 'g++'\n"
            "os.environ['CC_host'] = os.environ.get('CC_host') or shutil.which(host_cc_name) or host_cc_name\n"
            "os.environ['CXX_host'] = os.environ.get('CXX_host') or shutil.which(host_cxx_name) or host_cxx_name"
        ),
        "PR #65772 host/target compiler split",
    )
    replace_exact(
        path,
        'os.system("./configure --dest-cpu=" + DEST_CPU + " --dest-os=android --openssl-no-asm --cross-compiling")',
        (
            'command = [\n'
            '        sys.executable,\n'
            '        "./configure",\n'
            '        "--dest-cpu=" + DEST_CPU,\n'
            '        "--dest-os=android",\n'
            '        "--openssl-no-asm",\n'
            '        "--cross-compiling",\n'
            '    ] + configure_options\n'
            '    subprocess.run(command, check=True)'
        ),
        "PR #65772 subprocess configure forwarding",
    )


def apply_pr_65773(root: str) -> None:
    """PR #65773: compile Android NDK cpu-features.c implementation in zlib."""
    wrapper = os.path.join(root, "deps/zlib/android-cpu-features.c")
    wrapper_content = (
        "// Build the Android NDK CPU feature implementation as part of zlib.\n"
        "#include <cpu-features.c>\n"
    )
    if os.path.exists(wrapper) and read_file(wrapper) == wrapper_content:
        print(f"[skip] PR #65773 wrapper already present at {wrapper}")
    else:
        write_file(wrapper, wrapper_content)
        print(f"[ok]   PR #65773 wrapper created at {wrapper}")

    zlib_gyp = os.path.join(root, "deps/zlib/zlib.gyp")
    replace_exact(
        zlib_gyp,
        (
            "                'USE_FILE32API'\n"
            "              ],\n"
            "            }],\n"
        ),
        (
            "                'USE_FILE32API'\n"
            "              ],\n"
            "            }],\n"
            "            ['OS==\"android\"', {\n"
            "              'sources': [\n"
            "                '<(ZLIB_ROOT)/android-cpu-features.c',\n"
            "              ],\n"
            "            }],\n"
        ),
        "PR #65773 zlib.gyp android-cpu-features.c",
    )


def apply_pr_65774(root: str) -> None:
    """PR #65774: V8 trap-handler source selection for OS=='android' (target trap handler stays OFF)."""
    trap_h = os.path.join(root, "deps/v8/src/trap-handler/trap-handler.h")
    replace_exact(
        trap_h,
        "(V8_OS_LINUX || V8_OS_DARWIN || V8_OS_WIN) && \\\n    (!defined(_MSC_VER) || defined(__clang__))",
        "(V8_OS_LINUX || V8_OS_DARWIN || V8_OS_WIN) && !V8_OS_ANDROID && \\\n    (!defined(_MSC_VER) || defined(__clang__))",
        "PR #65774 trap-handler.h disable Android activation",
    )

    v8_gyp = os.path.join(root, "tools/v8_gypfiles/v8.gyp")
    # Adapted semantically from PR #65774 (main uses `OS in "... openharmony"`; v22.14.0 uses `OS=="..."` chains).
    replacements = [
        (
            """['OS=="linux" or OS=="mac" or OS=="ios" or OS=="freebsd"', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/handler-inside-posix.h',""",
            """['OS=="linux" or OS=="mac" or OS=="ios" or OS=="freebsd" or OS=="android"', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/handler-inside-posix.h',""",
            "PR #65774 v8.gyp x64 handler-inside-posix.h",
        ),
        (
            """['((_toolset=="host" and host_arch=="arm64" or _toolset=="target" and target_arch=="arm64") and (OS=="linux" or OS=="mac")) or ((_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac"))', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/handler-inside-posix.h',""",
            """['((_toolset=="host" and host_arch=="arm64" or _toolset=="target" and target_arch=="arm64") and (OS=="linux" or OS=="mac" or OS=="android")) or ((_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="android"))', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/handler-inside-posix.h',""",
            "PR #65774 v8.gyp arm64 handler-inside-posix.h",
        ),
        (
            """['(_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="win")', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/trap-handler-simulator.h',""",
            """['(_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="win" or OS=="android")', {
                    'sources': [
                      '<(V8_ROOT)/src/trap-handler/trap-handler-simulator.h',""",
            "PR #65774 v8.gyp arm64 trap-handler-simulator.h",
        ),
        (
            """['OS=="linux" or OS=="mac" or OS=="ios" or OS=="freebsd"', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-inside-posix.cc',""",
            """['OS=="linux" or OS=="mac" or OS=="ios" or OS=="freebsd" or OS=="android"', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-inside-posix.cc',""",
            "PR #65774 v8.gyp x64 handler-inside/outside-posix.cc",
        ),
        (
            """['((_toolset=="host" and host_arch=="arm64" or _toolset=="target" and target_arch=="arm64") and (OS=="linux" or OS=="mac" or OS=="ios")) or ((_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac"))', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-inside-posix.cc',""",
            """['((_toolset=="host" and host_arch=="arm64" or _toolset=="target" and target_arch=="arm64") and (OS=="linux" or OS=="mac" or OS=="ios" or OS=="android")) or ((_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="android"))', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-inside-posix.cc',""",
            "PR #65774 v8.gyp arm64 handler-inside/outside-posix.cc",
        ),
        (
            """['(_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="win")', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-outside-simulator.cc',""",
            """['(_toolset=="host" and host_arch=="x64" or _toolset=="target" and target_arch=="x64") and (OS=="linux" or OS=="mac" or OS=="win" or OS=="android")', {
                  'sources': [
                    '<(V8_ROOT)/src/trap-handler/handler-outside-simulator.cc',""",
            "PR #65774 v8.gyp arm64 handler-outside-simulator.cc",
        ),
    ]
    for old, new, label in replacements:
        replace_exact(v8_gyp, old, new, label)


def apply_libuv_4743(root: str) -> None:
    """libuv PR #4743 (closes #4742): switch deps/uv/uv.gyp from --std=gnu89 to --std=gnu11.

    deps/uv/src/unix/internal.h already includes <limits.h>, but Android NDK r28/r29 Bionic
    guards LLONG_MAX behind (__STDC_VERSION__ >= 199901L). Under --std=gnu89, linux.c fails
    with: error: use of undeclared identifier 'LLONG_MAX'.
    """
    uv_gyp = os.path.join(root, "deps/uv/uv.gyp")
    replace_exact(
        uv_gyp,
        (
            "            '-fvisibility=hidden',\n"
            "            '-g',\n"
            "            '--std=gnu89',\n"
            "            '-Wall',\n"
        ),
        (
            "            '-fvisibility=hidden',\n"
            "            '-g',\n"
            "            '--std=gnu11',\n"
            "            '-Wall',\n"
        ),
        "libuv PR #4743 uv.gyp --std=gnu11",
    )


def main() -> int:
    if len(sys.argv) != 2:
        print(f"Usage: {sys.argv[0]} <node-v22.14.0-source-dir>", file=sys.stderr)
        return 1
    root = sys.argv[1]
    if not os.path.isdir(root):
        print(f"Error: source directory does not exist: {root}", file=sys.stderr)
        return 1
    apply_pr_65772(root)
    apply_pr_65773(root)
    apply_pr_65774(root)
    apply_libuv_4743(root)
    print("All upstream Android arm64 patches (#65772, #65773, #65774, libuv #4743) applied cleanly.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

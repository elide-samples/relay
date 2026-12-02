#!/usr/bin/env python3
"""Build RelayKit for iPhoneOS using the compiler/plugins/graph resolved by Elide."""
import concurrent.futures
import hashlib
import json
import os
from pathlib import Path
import shlex
import subprocess
import sys
import tempfile


ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'ios/.dev/ios/app'
UI = ROOT / 'ui/.dev/ios/ui-ios'
M2 = ROOT / '.dev/dependencies/m2'
DEVICE = ROOT / 'ios/.dev/device'


def download(url, target, digest=None):
    if target.exists() and (digest is None or sha256(target) == digest):
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as scratch:
        temp = Path(scratch) / 'download'
        subprocess.run(['curl', '--fail', '--silent', '--show-error', '--location',
                        '--proto', '=https', '--output', temp, url], check=True)
        if digest and sha256(temp) != digest:
            raise ValueError(f'Checksum mismatch for {url}')
        temp.replace(target)


def sha256(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            digest.update(block)
    return digest.hexdigest()


def device_module(directory):
    group, simulator_module, version = directory.rsplit('/', 2)
    module = simulator_module.replace('iossimulatorarm64', 'iosarm64').replace('uikitsimarm64', 'uikitarm64')
    if module == simulator_module:
        raise ValueError(f'Unknown simulator module {simulator_module}')
    repo = 'https://dl.google.com/dl/android/maven2' if group.startswith('androidx/') else 'https://repo.maven.apache.org/maven2'
    relative = f'{group}/{module}/{version}'
    dest = DEVICE / 'm2' / relative
    metadata = dest / f'{module}-{version}.module'
    base = f'{repo}/{relative}'
    download(f'{base}/{metadata.name}', metadata)
    variant, = [v for v in json.loads(metadata.read_text())['variants'] if
                v['attributes'].get('org.jetbrains.kotlin.native.target') == 'ios_arm64' and
                v['attributes'].get('org.gradle.usage') == 'kotlin-api']
    paths = []
    for f in variant['files']:
        name = f['url']
        if name != Path(name).name or not name.endswith('.klib'):
            raise ValueError(f'Unexpected device artifact: {name}')
        download(f'{base}/{name}', dest / name, f['sha256'])
        paths.extend(['-l', str(dest / name)])
    return paths


def args(path):
    return shlex.split(path.read_text())


def main():
    output = Path(sys.argv[1]).resolve()
    tasks = [args(p) for p in (UI/'konanc.args', APP/'konanc.args', APP/'framework/konanc.args')]
    dirs = sorted({str(Path(arg).relative_to(M2).parent) for task in tasks for arg in task if arg.startswith(str(M2) + '/')})
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        libs = dict(zip(dirs, pool.map(device_module, dirs)))
    for task in tasks:
        home = Path(next(a.split('=', 1)[1] for a in task if a.startswith('-Dkonan.home=')))
        # Use the same compiler plugins, common sources, module boundaries and flags as the simulator.
        inputs = iter(task[task.index('konanc') + 1:])
        seen = set()
        command = [str(home/'bin/konanc')]
        for arg in inputs:
            if arg == '-l':
                lib = next(inputs)
                if lib.startswith(str(M2) + '/'):
                    key = str(Path(lib).relative_to(M2).parent)
                    if key not in seen:
                        command.extend(libs[key])
                        seen.add(key)
                    continue
                command.append('-l')
                arg = lib
            if arg == '-g':
                command.append('-opt')
                continue
            arg = (arg.replace(str(APP/'framework'), str(output)).replace(str(APP)+'/', str(output)+'/')
                   .replace(str(UI)+'/', str(output)+'/').replace('ios_simulator_arm64', 'ios_arm64'))
            command.append(arg)
        subprocess.run(command, check=True, env=dict(os.environ, KONAN_DATA_DIR=str(home.parent/'data')))


if __name__ == '__main__':
    main()

from pathlib import Path
import hashlib
import zipfile

dist = Path('dist')
jar = dist / 'raid.jar'
archive = dist / 'Raid-0.1.4-windows.zip'


def checksum(path):
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    path.with_suffix(path.suffix + '.sha256').write_text(digest)
    return digest


checksum(jar)
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as package:
    for path in sorted(Path('installer').iterdir()):
        package.write(path, path.name)
    for path in (jar, dist / 'raid.jar.sha256', Path('workshop/INSTALL.txt')):
        package.write(path, path.name)

with zipfile.ZipFile(archive) as package:
    if package.testzip():
        raise ValueError('Invalid ZIP')
digest = checksum(archive)
(dist / 'Raid-0.1.4-SHA256SUMS.txt').write_text(
    ''.join(f'{checksum(path)}  {path.name}\n' for path in (jar, archive)))
template = Path('workshop/Install-Raid.cmd').read_text()
(dist / 'Install-Raid.cmd').write_text(template.replace('@SHA256@', digest))

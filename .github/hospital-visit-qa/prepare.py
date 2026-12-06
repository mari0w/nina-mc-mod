from pathlib import Path
from urllib.request import urlretrieve
import concurrent.futures
import json
import shutil
import sys
import zipfile

root=Path('/tmp/nina-hospital-tools')
root.mkdir(exist_ok=True)
lib=root/'lib'
lib.mkdir(exist_ok=True)
def fetch(url, name):
    path=root/name
    if not path.exists():
        path.parent.mkdir(parents=True,exist_ok=True)
        urlretrieve(url,path)
    return path

release=json.loads(fetch('https://piston-meta.mojang.com/v1/packages/1b9e8c024b5f63994b6fe842d1adec0ea25bc264/26.3.json','metadata.json').read_text())
downloads=[(item['url'],name+'.jar') for name,item in release['downloads'].items() if name in {'server','client'}]
for libspec in release['libraries']:
    if any(rule['action']=='allow' and rule.get('os',{}).get('name','linux')!='linux' for rule in libspec.get('rules',[])):
        continue
    artifact=libspec.get('downloads',{}).get('artifact')
    if artifact:
        downloads.append((artifact['url'],'lib/'+Path(artifact['path']).name))
assets=json.loads(fetch(release['assetIndex']['url'],f"asset-store/indexes/{release['assetIndex']['id']}.json").read_text())
for name,item in assets['objects'].items():
    if name.endswith(('/en_us.json','/zh_cn.json','.png','.mcmeta','.zip')) or any(token in name for token in ('font/','pack.mcmeta','/resourcepacks/','panorama','icons/','/textures/environment/')):
        h=item['hash']
        downloads.append((f'https://resources.download.minecraft.net/{h[:2]}/{h}',f'asset-store/objects/{h[:2]}/{h}'))
maven='https://maven.fabricmc.net/'
fabric='net/fabricmc/fabric-api/fabric-api/0.168.0+26.3/fabric-api-0.168.0+26.3.jar'
loader='net/fabricmc/fabric-loader/0.20.1/fabric-loader-0.20.1'
downloads.extend([(maven+fabric,'fabric-api.jar'),(maven+loader+'.jar','lib/fabric-loader.jar')])
meta=json.loads(fetch(maven+loader+'.json','loader.json').read_text())
for side in ('common','server','client'):
    for entry in meta['libraries'][side]:
        group,name,version=entry['name'].split(':')
        filename=f'{name}-{version}.jar'
        downloads.append((entry['url']+f"{group.replace('.','/')}/{name}/{version}/{filename}",'lib/'+filename))
with concurrent.futures.ThreadPoolExecutor(max_workers=12) as workers:
    list(workers.map(lambda entry: fetch(*entry),dict.fromkeys(downloads)))
with zipfile.ZipFile(root/'server.jar') as jar:
    name=next(name for name in jar.namelist() if name.startswith('META-INF/versions/') and name.endswith('.jar'))
    with jar.open(name) as source,(root/'server-core.jar').open('wb') as target:
        shutil.copyfileobj(source,target)
with zipfile.ZipFile(root/'fabric-api.jar') as jar:
    for name in jar.namelist():
        if name.startswith('META-INF/jars/') and name.endswith('.jar'):
            (lib/Path(name).name).write_bytes(jar.read(name))
with zipfile.ZipFile(lib/'fabric-loader.jar') as jar:
    name=next(name for name in jar.namelist() if name.endswith('mixinextras-fabric-0.5.5.jar'))
    (lib/Path(name).name).write_bytes(jar.read(name))
shutil.copy(sys.argv[1],root/'nina-hospital-visit.jar')
target=root/'visit'
for folder in ('classes','server/mods','client/mods','client/runtime','shots'):
    (target/folder).mkdir(parents=True,exist_ok=True)
for name in ('run.sh','HospitalServerSmoke.java','HospitalClientSmoke.java'):
    shutil.copy(Path(__file__).parent/name,target/name)

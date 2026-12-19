import json, os, struct, urllib.request, zipfile, zlib
LIBS = {
 "libs/tensura.jar": "8ba94ad41b4bb7ae69e386037ebed801c7e55c1c719e253b93b82c7f4259e2a948c32fdac29c94c082772b155229d0a3614d692ebbe093d1477260a20d266b6a",
 "libs/manascore.jar": "2e9ae47175df3f4c28132cc04269405e65fc131aa405f8160cce4082e41797d47c3d8080f96d86a83b7cddb4ea390b8c688184961307b7499ba30062e7d5e7a7",
}
os.makedirs("libs", exist_ok=True)
for dest, h in LIBS.items():
    if os.path.exists(dest): continue
    req = urllib.request.Request(f"https://api.modrinth.com/v2/version_file/{h}?algorithm=sha512", headers={"User-Agent":"narutsaka-tensura-ci"})
    data = json.load(urllib.request.urlopen(req))
    url = data["files"][0]["url"]
    print("Descargando", dest, url)
    urllib.request.urlretrieve(url, dest)
COLORS = {"neren":"0c7a4a","nishio":"69e1c8","honekushi":"b8a140","sura":"5f1980","nikola":"9365ea","francisco":"117735","tsuki":"edb9c6","uraume":"ed0346","iraklis":"a71cfd","michael":"0acf45","math":"7e676e","kurt":"607bd9","tanaka":"0292e0","nuke":"6c2bfb","ness":"a3f5d7","aki":"6fd394","james":"b4cc34","masachika":"6b268e","bin":"c1111b"}
def png(path, hexcolor):
    if os.path.exists(path): return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    r,g,b = bytes.fromhex(hexcolor)
    raw = b"".join(b"\x00" + bytes([r,g,b])*16 for _ in range(16))
    def chunk(t, d): return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB",16,16,8,2,0,0,0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")
    open(path,"wb").write(data)
base="src/main/resources/assets/narutsaka_tensura/textures"
for name,color in COLORS.items():
    png(f"{base}/skill/{name}.png", color)
    png(f"{base}/item/{name}_skill.png", color)
png(f"{base}/item/skill_disc.png","c8c8c8")
png(f"{base}/item/bone_lance.png","c8c8c8")
png(f"{base}/race/kuro.png","282828")
print("Preparado")

for jar in ["libs/manascore.jar","libs/tensura.jar"]:
    if os.path.exists(jar):
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if n.startswith("META-INF/jars/") and n.endswith(".jar"):
                    out=os.path.join("libs", os.path.basename(n))
                    if not os.path.exists(out):
                        open(out,"wb").write(z.read(n)); print("Extraido",out)

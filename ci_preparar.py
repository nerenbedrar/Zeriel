import json, os, struct, urllib.request, zipfile, zlib
LIBS = {
 "libs/tensura.jar": "8ba94ad41b4bb7ae69e386037ebed801c7e55c1c719e253b93b82c7f4259e2a948c32fdac29c94c082772b155229d0a3614d692ebbe093d1477260a20d266b6a",
 "libs/manascore.jar": "2e9ae47175df3f4c28132cc04269405e65fc131aa405f8160cce4082e41797d47c3d8080f96d86a83b7cddb4ea390b8c688184961307b7499ba30062e7d5e7a7",
}
import base64
# Binarios Soul Commander v0.3.0 (texturas detalladas + empty.nbt) en base64:
# el snapshot de GitHub solo admite UTF-8, se decodifican aqui antes de compilar.
if os.path.exists("ci_assets/manifest.json"):
    for name,dest in json.load(open("ci_assets/manifest.json")).items():
        os.makedirs(os.path.dirname(dest),exist_ok=True)
        open(dest,"wb").write(base64.b64decode(open(f"ci_assets/{name}").read()))
        print("Decodificado",dest)
os.makedirs("libs", exist_ok=True)
for dest, h in LIBS.items():
    if os.path.exists(dest): continue
    req = urllib.request.Request(f"https://api.modrinth.com/v2/version_file/{h}?algorithm=sha512", headers={"User-Agent":"narutsaka-tensura-ci"})
    data = json.load(urllib.request.urlopen(req))
    url = data["files"][0]["url"]
    print("Descargando", dest, url)
    urllib.request.urlretrieve(url, dest)
# Colores por personaje (pelo/ropa/acento segun disenos Narutsaka)
COLORS = {
"neren":("1a1a2e","f5f5f5","c0392b"),"nishio":("2c3e50","ecf0f1","16a085"),
"honekushi":("ecf0f1","2c3e50","e74c3c"),"sura":("5f1980","f39c12","e74c3c"),
"nikola":("34495e","f1c40f","3498db"),"francisco":("117735","f5f5f5","e67e22"),
"tsuki":("edb9c6","ffffff","8e44ad"),"uraume":("edf6f9","a8dadc","e63946"),
"iraklis":("7d3c0a","f39c12","c0392b"),"michael":("f1c40f","2c3e50","27ae60"),
"math":("2c3e50","95a5a6","f1c40f"),"kurt":("607bd9","ecf0f1","2c3e50"),
"tanaka":("0292e0","ffffff","f39c12"),"nuke":("1c1c1c","f1c40f","e74c3c"),
"ness":("16a085","ecf0f1","f39c12"),"aki":("e67e22","2c3e50","ecf0f1"),
"james":("8e44ad","f5b7d0","16a085"),"masachika":("6b268e","f5f5f5","e74c3c"),
"bin":("c1111b","f5f5f5","2c3e50"),
# Vacias (placeholder procedural hasta que Izan pase sprites)
"gremmi":("8e44ad","1a1a2e","f1c40f"),"hiori":("27ae60","f5f5f5","e67e22"),
"juhgram":("2c3e50","bdc3c7","c0392b"),"kuni":("16a085","ecf0f1","f39c12"),
"miki":("e91e63","ffffff","2c3e50"),"murasakibara":("6c3483","f5b7d0","1a1a2e"),
"natsuki":("f39c12","ffffff","8e44ad"),"roger":("c0392b","2c3e50","ecf0f1"),
"santiago":("2980b9","ffffff","e74c3c"),"shade":("111111","5d6d7e","8e44ad"),
"sugaru":("f5b7d0","ffffff","e91e63"),"wolfgang":("7d3c0a","ecf0f1","2c3e50"),
"zack":("1abc9c","2c3e50","f1c40f"),
# Notas del espacio
"ace":("e67e22","f39c12","c0392b"),"ari":("27ae60","1a1a2e","f5f5f5"),
"drew":("229954","a9dfbf","7d3c0a"),"grate":("5d6d7e","ecf0f1","e74c3c"),
# Ultimate vacias + Ultimate Kuro
"izan":("1a1a2e","f1c40f","c0392b"),"kumoko":("ffffff","2c3e50","e91e63"),
"orochi":("145a32","f1c40f","8e44ad"),"kuro_ultimate":("111111","e74c3c","f1c40f"),
"zeriel":("2ecc71","2471a3","f1c40f")}
def png(path, colors):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if isinstance(colors,str): colors=(colors,colors,colors)
    cols=[bytes.fromhex(c) for c in colors]
    S=32; rows=[]
    seed=sum(ord(ch) for ch in os.path.basename(path))
    for y in range(S):
        row=b"\x00"
        for x in range(S):
            if x in (0,S-1) or y in (0,S-1): c=cols[2]
            elif (x-16)**2+(y-13)**2<36: c=cols[1]      # cara
            elif y<10 and abs(x-16)<9: c=cols[0]          # pelo
            elif y>22: c=cols[0]                          # ropa
            elif (x+y+seed)%7==0: c=cols[2]               # acento
            else: c=cols[1]
            row+=c
        rows.append(row)
    raw=b"".join(rows)
    def chunk(t,d): return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    data=b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">IIBBBBB",S,S,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(raw))+chunk(b"IEND",b"")
    open(path,"wb").write(data)
base="src/main/resources/assets/narutsaka_tensura/textures"
for name,color in COLORS.items():
    png(f"{base}/skill/{name}.png", color)
    png(f"{base}/item/{name}_skill.png", color)
png(f"{base}/item/skill_disc.png",("2c3e50","bdc3c7","e74c3c"))
png(f"{base}/item/bone_lance.png",("ecf0f1","bdc3c7","7f8c8d"))
RACES = {
"kuro":("111111","2c3e50","e74c3c"),"cucaracha":("4e342e","8d6e63","111111"),
"blattodea":("3e2723","a1887f","c0392b"),"cucaracha_divina":("f1c40f","111111","ffffff"),
"orochi":("145a32","2c3e50","8e44ad"),"orochi_dragon":("1e8449","f1c40f","c0392b"),
"orochi_rey_demonio":("6c3483","111111","e74c3c"),
"orochi_rey_dragon_demoniaco":("145a32","6c3483","f1c40f"),
"orochi_gran_rey_demonio_draconico":("111111","f1c40f","8e44ad"),
"arana":("2c3e50","ecf0f1","c0392b"),"ookamigumo":("4a235a","ecf0f1","e91e63"),
"reina_arana":("880e4f","f5b7d0","f1c40f")}
for name,color in RACES.items():
    png(f"{base}/race/{name}.png", color)
print("Preparado")

for jar in ["libs/manascore.jar","libs/tensura.jar"]:
    if os.path.exists(jar):
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if n.startswith("META-INF/jars/") and n.endswith(".jar"):
                    out=os.path.join("libs", os.path.basename(n))
                    if not os.path.exists(out):
                        open(out,"wb").write(z.read(n)); print("Extraido",out)

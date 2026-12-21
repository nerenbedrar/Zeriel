#!/usr/bin/env bash
# WYBIE - prueba en IsardVDI / Ubuntu Server (16 GB RAM, sin GPU)
# Uso tras instalar Ubuntu y entrar por consola/SSH:
#   bash install-wybie.sh
set -euo pipefail

MODEL="${WYBIE_MODEL:-qwen2.5:7b}"
DIR="$HOME/wybie"
mkdir -p "$DIR/workspace" "$DIR/memory"

echo "== Actualizando e instalando base =="
sudo apt-get update
sudo apt-get install -y curl ca-certificates python3

if ! command -v ollama >/dev/null 2>&1; then
  echo "== Instalando Ollama =="
  curl -fsSL https://ollama.com/install.sh | sh
fi

echo "== Descargando modelo $MODEL (tarda, es lo gordo) =="
ollama pull "$MODEL"

cat > "$DIR/wybie.py" <<'PY'
#!/usr/bin/env python3
"""WYBIE: chat local con Ollama + busqueda sencilla en internet.
Comandos: /buscar <texto>  /salir
Solo escribe dentro de ~/wybie/workspace si se le pide guardar una nota con /nota <texto>.
"""
import json, os, re, sys, urllib.parse, urllib.request

MODEL = os.environ.get("WYBIE_MODEL", "qwen2.5:7b")
BASE = os.path.expanduser("~/wybie")
SYSTEM = ("Eres WYBIE, la IA local de Izan Drago. Responde en espanol, directo y breve. "
          "Si te dan resultados de busqueda, usalos y di de donde salen. No inventes datos.")

def ollama(messages):
    data = json.dumps({"model": MODEL, "messages": messages, "stream": False}).encode()
    req = urllib.request.Request("http://localhost:11434/api/chat", data=data,
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=600) as r:
        return json.load(r)["message"]["content"]

def buscar(q):
    url = "https://lite.duckduckgo.com/lite/?q=" + urllib.parse.quote(q)
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    html = urllib.request.urlopen(req, timeout=20).read().decode("utf-8", "ignore")
    links = re.findall(r'<a[^>]+href="([^"]+)"[^>]*>(.*?)</a>', html, re.S)
    out = []
    for href, text in links:
        text = re.sub("<[^>]+>", "", text).strip()
        if text and href.startswith("http") and "duckduckgo.com" not in href:
            out.append(f"- {text}: {href}")
        if len(out) >= 5:
            break
    return "\n".join(out) or "(sin resultados)"

def main():
    msgs = [{"role": "system", "content": SYSTEM}]
    print(f"WYBIE lista ({MODEL}). /buscar <texto> | /nota <texto> | /salir")
    while True:
        try:
            user = input("Izan> ").strip()
        except (EOFError, KeyboardInterrupt):
            print(); return
        if not user:
            continue
        if user == "/salir":
            return
        if user.startswith("/nota "):
            with open(os.path.join(BASE, "memory", "notas.md"), "a", encoding="utf-8") as f:
                f.write("- " + user[6:] + "\n")
            print("WYBIE> Nota guardada.")
            continue
        if user.startswith("/buscar "):
            q = user[8:]
            try:
                res = buscar(q)
            except Exception as e:
                print(f"WYBIE> No pude buscar: {e}"); continue
            print(res)
            user = f"Busca y resume esto: {q}\nResultados:\n{res}"
        msgs.append({"role": "user", "content": user})
        try:
            ans = ollama(msgs)
        except Exception as e:
            print(f"WYBIE> Error con Ollama: {e}"); msgs.pop(); continue
        msgs.append({"role": "assistant", "content": ans})
        print("WYBIE>", ans)

if __name__ == "__main__":
    main()
PY
chmod +x "$DIR/wybie.py"

cat > "$DIR/README-WYBIE.md" <<'MD'
# WYBIE en IsardVDI

Estado 2026-12-21: maquina creada con 16 GB RAM, instalador de Ubuntu pendiente de que Izan lo acabe en casa (desde el movil no le iban las teclas). Maquina dejada abierta; Zeriel se desconecta y vuelve cuando Izan diga que la instalacion esta hecha.

## Cuando Ubuntu este instalado
1. Entra en la maquina y copia/pega `install-wybie.sh`, o pasaselo a Zeriel y lo ejecuta el.
2. `bash install-wybie.sh` instala Ollama, descarga qwen2.5:7b (cabe en 16 GB, CPU) y crea `~/wybie/wybie.py`.
3. Arranca: `python3 ~/wybie/wybie.py`
4. Prueba: `di hola`, luego `/buscar quien gano ayer el partido` o lo que sea sencillo.

## Notas
- Sin GPU ira lento en respuestas largas: normal, es prueba antes del servidor de casa.
- Internet: solo busqueda sencilla DuckDuckGo Lite, sin claves.
- No exponer el puerto 11434 fuera de la maquina.
- Entrenarla (QLoRA) y poco filtro: ver `mini-agente-ia-local.md`, eso va en el servidor con GPU, no en esta VM.
MD

echo
echo "== WYBIE instalada =="
echo "Arranca con: python3 $DIR/wybie.py"
# TODO futuro: /guardar TXT/MD/CSV/JSON, web contraseña un puerto, entrenamiento QLoRA

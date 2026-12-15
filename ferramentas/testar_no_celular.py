#!/usr/bin/env python3
"""
Teste do CleitinAI no SEU celular, pelo cabo USB (ADB).

Uso (no notebook, com o celular ligado no cabo e DESBLOQUEADO):
    python3 testar_no_celular.py              # instala a versão mais nova e testa tudo
    python3 testar_no_celular.py --sem-instalar
    python3 testar_no_celular.py --so spotify  # só um grupo: basico, entender, apps, tela, spotify, livro, ligacao, ia
    python3 testar_no_celular.py --config     # muda a playlist, o livro, o contato...

No fim sai um relatório (relatorio-AAAA-MM-DD-HHMM.txt) e prints das falhas na pasta "falhas".
Mande o relatório para o Claude.

O que NÃO é testado aqui: sua voz, o microfone e o "Cleitin" acordando (isso é só falando).
Nenhum teste faz ligação de verdade: "liga pra minha mãe" só abre o discador.
"""
import argparse
import datetime
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.request

APK_URL = "https://github.com/JosielSantos16/CleitinAI-app/releases/latest/download/CleitinAI.apk"
PACOTE = "com.cleitin.ai"
SERVICO = "com.cleitin.ai/com.cleitin.ai.CleitinService"
PASTA = os.path.dirname(os.path.abspath(__file__))
ARQ_CONFIG = os.path.join(PASTA, "teste_config.json")


# ===================================================================== adb
def adb(*args, timeout=60, binario=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    return r.stdout if binario else r.stdout.decode("utf-8", "replace")


def sh(cmd, timeout=30):
    return adb("shell", cmd, timeout=timeout)


def foco():
    """Pacote do app que está na tela."""
    out = sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")
    for linha in out.splitlines():
        m = re.search(r"\s([a-zA-Z][\w.]+)/[\w.$]+", linha)
        if m:
            return m.group(1)
    return ""


def musica(pacote="com.spotify.music"):
    """(tocando?, descrição) da sessão de mídia do app."""
    out = sh("dumpsys media_session", timeout=20)
    i = out.find(f"package={pacote}")
    if i < 0:
        return False, ""
    b = out[i:i + 4000]
    estado = re.search(r"state=PlaybackState \{state=(\w+)", b)
    desc = re.search(r"description=([^\n]*)", b)
    tocando = estado is not None and estado.group(1) in ("3", "PLAYING")
    return tocando, (desc.group(1).strip() if desc else "")


def registro():
    """Linhas da etiqueta CleitinTeste desde o último 'logcat -c', como (tipo, texto)."""
    out = adb("logcat", "-d", "-s", "CleitinTeste:I", timeout=20)
    linhas = []
    for l in out.splitlines():
        m = re.search(r"CleitinTeste\s*:\s*(\w+): (.*)$", l)
        if m:
            linhas.append((m.group(1), m.group(2)))
    return linhas


def mandar(texto):
    texto = texto.replace('"', "").replace("'", " ").replace("`", "").replace("$", "")
    sh(f'am broadcast -a com.cleitin.ai.TESTE -n {PACOTE}/.Teste --es texto "{texto}"')


def ler_tela():
    adb("logcat", "-c")
    sh(f"am broadcast -a com.cleitin.ai.TELA -n {PACOTE}/.Teste")
    for _ in range(20):
        time.sleep(0.3)
        r = registro()
        if any(t == "TELA" and x == "fim" for t, x in r):
            return [x for t, x in r if t in ("ITEM", "TEXTO")]
        if any(t == "TELA" and "sem acessibilidade" in x for t, x in r):
            return None
    return []


def print_tela(nome):
    os.makedirs(os.path.join(PASTA, "falhas"), exist_ok=True)
    arq = os.path.join(PASTA, "falhas", re.sub(r"[^\w-]+", "_", nome)[:60] + ".png")
    with open(arq, "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binario=True))
    return arq


def inicio():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(1.2)


# ===================================================================== verificações
class Estado:
    """O que dá para olhar depois de mandar um comando (lido só quando a verificação pede)."""

    def __init__(self):
        self.logs = registro()

    @property
    def falas(self):
        return [x for t, x in self.logs if t in ("DIZ", "AVISO", "ERRO", "AGENTE")]

    def disse(self, padrao):
        return any(re.search(padrao, x, re.I) for x in self.falas)


def disse(padrao):
    return lambda e: e.disse(padrao)


def no_app(padrao):
    return lambda e: re.search(padrao, foco() or "") is not None


def fora_do(padrao):
    return lambda e: (f := foco()) != "" and re.search(padrao, f) is None


def tocando(sim=True):
    return lambda e: musica()[0] == sim


def todos(*cs):
    return lambda e: all(c(e) for c in cs)


ERRO_COTA = r"limite|cota|nenhuma IA"

resultados = []


def teste(grupo, nome, comando, checar, timeout=12, nao_pode=None):
    """Manda o comando e espera `checar` dar certo (olhando a cada 0,5 s) até o tempo acabar."""
    adb("logcat", "-c")
    t0 = time.time()
    mandar(comando)
    ok = False
    e = None
    while time.time() - t0 < timeout:
        time.sleep(0.5)
        e = Estado()
        if nao_pode and e.disse(nao_pode):
            break
        try:
            if checar(e):
                ok = True
                break
        except Exception:
            pass
    tempo = time.time() - t0
    e = e or Estado()
    falas = e.falas
    print_arq = "" if ok else print_tela(f"{grupo}-{nome}")
    simbolo = "✅" if ok else "❌"
    print(f"  {simbolo} {nome:<38} {tempo:5.1f}s   {(falas[-1] if falas else '(sem resposta)')[:90]}")
    resultados.append({"grupo": grupo, "nome": nome, "comando": comando, "ok": ok, "tempo": round(tempo, 1),
                       "falas": falas, "foco": foco(), "print": print_arq})
    return ok


# ===================================================================== preparação
def configurar(forcar=False):
    cfg = {}
    if os.path.exists(ARQ_CONFIG) and not forcar:
        with open(ARQ_CONFIG, encoding="utf-8") as f:
            cfg = json.load(f)
        return cfg
    print("\nResponda uma vez (fica salvo em teste_config.json; deixe vazio para pular o teste):")
    cfg["playlist"] = input("  Nome de uma playlist SUA no Spotify: ").strip()
    cfg["livro"] = input("  Nome (ou parte do nome) de um PDF no celular: ").strip()
    cfg["capitulo"] = input("  Um capítulo/assunto desse livro: ").strip()
    cfg["contato"] = input("  Contato para testar \"liga pra...\" (só abre o discador) [mãe]: ").strip() or "mãe"
    cfg["ia"] = input("  Testar a IA também? Gasta um pouco de cota (s/n) [s]: ").strip().lower() != "n"
    with open(ARQ_CONFIG, "w", encoding="utf-8") as f:
        json.dump(cfg, f, ensure_ascii=False, indent=2)
    return cfg


def preparar(instalar):
    out = adb("devices")
    aparelhos = [l.split()[0] for l in out.splitlines()[1:] if l.strip().endswith("device")]
    if not aparelhos:
        sys.exit("Nenhum celular encontrado. Ligue o cabo, ative a Depuração USB e aceite o aviso no celular.")
    if len(aparelhos) > 1:
        sys.exit("Mais de um aparelho ligado; deixe só o celular.")
    print(f"Celular: {sh('getprop ro.product.model').strip()} (Android {sh('getprop ro.build.version.release').strip()})")

    if instalar:
        print("Baixando a versão mais nova do CleitinAI…")
        apk = os.path.join(tempfile.gettempdir(), "CleitinAI-teste.apk")
        urllib.request.urlretrieve(APK_URL, apk)
        print("Instalando por cima…")
        r = adb("install", "-r", apk, timeout=300)
        if "Success" not in r:
            sys.exit("A instalação falhou:\n" + r)
    versao = re.search(r"versionName=(\S+)", sh(f"dumpsys package {PACOTE}"))
    print(f"CleitinAI {versao.group(1) if versao else '(não instalado?)'}")

    # deixa a tela ligada durante o teste e dá as permissões
    sh("svc power stayon usb")
    sh("input keyevent KEYCODE_WAKEUP")
    for p in ["RECORD_AUDIO", "READ_CONTACTS", "READ_CALENDAR", "WRITE_CALENDAR", "POST_NOTIFICATIONS",
              "ANSWER_PHONE_CALLS"]:
        sh(f"pm grant {PACOTE} android.permission.{p} 2>/dev/null")
    sh(f"appops set {PACOTE} MANAGE_EXTERNAL_STORAGE allow")
    sh(f"appops set {PACOTE} WRITE_SETTINGS allow")

    # acessibilidade
    ativos = sh("settings get secure enabled_accessibility_services").strip()
    if SERVICO not in ativos:
        novo = SERVICO if ativos in ("", "null") else ativos + ":" + SERVICO
        sh(f"settings put secure enabled_accessibility_services {novo}")
        sh("settings put secure accessibility_enabled 1")
        time.sleep(2)
    if ler_tela() is None:
        sys.exit("A acessibilidade do CleitinAI está desligada. Ligue em Configurações > Acessibilidade e rode de novo.")
    print("Acessibilidade ligada. Começando…  (não mexa no celular até terminar)\n")


def instalado(pacote):
    return pacote in sh(f"pm list packages {pacote}")


# ===================================================================== os testes
def grupo_basico(cfg):
    print("BÁSICO")
    teste("basico", "ajuda", "o que você sabe fazer", disse(r"lanterna|•"))
    teste("basico", "lanterna liga", "liga a lanterna", disse(r"lanterna.*lig|ligu|acend"))
    teste("basico", "lanterna desliga", "desliga a lanterna", disse(r"lanterna.*deslig|deslig|apag"))
    teste("basico", "volume", "aumenta o volume", disse(r"volume"))
    teste("basico", "anotar", "anota teste automático do Cleitin", disse(r"anot|nota"))
    teste("basico", "agenda amanhã", "o que eu tenho amanhã", disse(r"amanh|agenda|compromisso|nada"))
    teste("basico", "frase com o nome", "Cleitin, liga a lanterna por favor", disse(r"lanterna"))
    teste("basico", "lanterna desliga (2)", "desliga a lanterna", disse(r"deslig|apag"))


def grupo_apps(cfg):
    print("APPS")
    inicio()
    if instalado("com.google.android.youtube"):
        teste("apps", "abrir YouTube", "abre o YouTube", no_app(r"youtube"))
        teste("apps", "fechar a tela atual", "fecha a tela atual", fora_do(r"youtube"))
    teste("apps", "tela inicial", "vai pra tela inicial", no_app(r"launcher|home"))
    teste("apps", "abrir configurações", "abre as configurações", no_app(r"settings"))
    teste("apps", "fechar esse app", "fecha esse app", fora_do(r"settings"))
    if instalado("com.whatsapp"):
        teste("apps", "app com erro de digitação", "abre o whatsaap", no_app(r"whatsapp"))
    inicio()


def grupo_tela(cfg):
    print("TELA (dentro das Configurações)")
    inicio()
    sh("am start -a android.settings.SETTINGS")
    time.sleep(2)
    teste("tela", "desce", "desce", disse(r"desci"))
    teste("tela", "sobe", "sobe", disse(r"subi"))
    teste("tela", "ir para o fim", "vai pro final da lista", disse(r"cheguei ao fim"), timeout=25)
    teste("tela", "ir para o topo", "vai pro topo", disse(r"cheguei ao topo"), timeout=25)
    teste("tela", "ir para a letra S", "vai pra letra S", disse(r"cheguei na letra s"), timeout=25)
    teste("tela", "fechar a tela atual", "fecha a tela atual", fora_do(r"settings"))
    inicio()


def grupo_spotify(cfg):
    if not instalado("com.spotify.music"):
        print("SPOTIFY: não instalado, pulando")
        return
    print("SPOTIFY")
    teste("spotify", "continuar o que eu ouvia", "toque a playlist que eu estava ouvindo", tocando(True), timeout=15)
    teste("spotify", "pausar", "pausa a música", tocando(False))
    if cfg.get("playlist"):
        p = cfg["playlist"]
        teste("spotify", "minha playlist", f"toca minha playlist {p}",
              todos(disse(r"tocando a sua playlist"), tocando(True)), timeout=25, nao_pode=r"não achei")
        teste("spotify", "ir para a letra C", "vai pras músicas com a letra C", disse(r"cheguei na letra c"),
              timeout=30, nao_pode=r"não achei|rolei a lista toda")
        teste("spotify", "próxima música", "próxima música", disse(r"próxima"))
        teste("spotify", "pausar (2)", "pausa a música", tocando(False))
    teste("spotify", "fechar o Spotify", "fecha a tela atual", fora_do(r"spotify"))
    inicio()


def grupo_livro(cfg):
    if not cfg.get("livro"):
        print("LIVRO: sem livro configurado, pulando")
        return
    print("LIVRO")
    cap = cfg.get("capitulo", "")
    pedido = f"abra o acrobat o livro {cfg['livro']}" + (f" no capítulo de {cap}" if cap else "")
    teste("livro", "abrir livro no capítulo", pedido,
          disse(r"pronto|começa na página|abri \""), timeout=60, nao_pode=r"não achei|não consegui")
    time.sleep(2)
    teste("livro", "fechar o leitor", "fecha a tela atual", fora_do(r"adobe|reader|pdf"))
    inicio()


def grupo_ligacao(cfg):
    print("LIGAÇÃO (só abre o discador, não liga)")
    contato = cfg.get("contato", "mãe")
    teste("ligacao", f"achar contato ({contato})", f"liga pra minha {contato}" if contato in ("mãe", "mae", "pai") else f"liga para {contato}",
          no_app(r"dialer|phone|contacts|telecom|incallui"), timeout=10, nao_pode=r"não achei")
    inicio()
    teste("ligacao", "encerrar sem ligação", "encerra a chamada", disse(r"encerr|não achei o botão"), timeout=10)
    inicio()


def grupo_entender(cfg):
    print("ENTENDER SEM IA (frases de jeitos diferentes, contas, apps)")
    inicio()
    teste("entender", "conta", "quanto é 17 vezes 23", disse(r"391"))
    teste("entender", "porcentagem", "calcula 20% de 350", disse(r"\b70\b"))
    teste("entender", "idade pelo ano", "qual minha idade se nasci em 2002", disse(r"anos"))
    teste("entender", "dias para o natal", "quantos dias faltam pro natal", disse(r"dia|hoje"))
    teste("entender", "que horas são", "que horas são", disse(r"\d{1,2}:\d{2}"))
    teste("entender", "tá escuro", "tá muito escuro aqui", disse(r"lanterna"))
    teste("entender", "apaga a luz", "apaga a luz", disse(r"lanterna|deslig|apag"))
    teste("entender", "não tô ouvindo", "não tô ouvindo nada", disse(r"volume"))
    teste("entender", "entra no zap", "entra no zap", no_app(r"whatsapp"))
    inicio()
    teste("entender", "tradutor", "traduz bom dia para inglês", no_app(r"translate|chrome|browser"))
    inicio()
    apps = ["bloco de notas", "calculadora", "calendário", "câmera", "chrome", "contatos", "duolingo", "galeria",
            "gmail", "instagram", "linkedin", "facebook", "tiktok", "tradutor", "youcut", "acrobat", "spotify", "youtube"]
    for app in apps:
        teste("entender", f"abrir {app}", f"abre o {app}", fora_do(r"launcher|cleitin"), timeout=8)
        inicio()


def grupo_ia(cfg):
    if not cfg.get("ia", True):
        print("IA: desligado na configuração do teste, pulando")
        return
    print("IA (gasta um pouco de cota)")
    teste("ia", "pergunta livre", "me conta uma curiosidade curta sobre o espaço",
          disse(r"🤖"), timeout=90, nao_pode=ERRO_COTA)
    inicio()


GRUPOS = {"basico": grupo_basico, "entender": grupo_entender, "apps": grupo_apps, "tela": grupo_tela, "spotify": grupo_spotify,
          "livro": grupo_livro, "ligacao": grupo_ligacao, "ia": grupo_ia}


# ===================================================================== relatório
def relatorio():
    agora = datetime.datetime.now()
    ok = sum(1 for r in resultados if r["ok"])
    linhas = [f"RELATÓRIO DO TESTE DO CLEITINAI — {agora:%d/%m/%Y %H:%M}",
              f"Celular: {sh('getprop ro.product.model').strip()}",
              f"Versão: {(re.search(r'versionName=(\S+)', sh(f'dumpsys package {PACOTE}')) or [None, '?'])[1]}",
              f"Resultado: {ok} de {len(resultados)} passaram", ""]
    for r in resultados:
        linhas.append(f"{'OK  ' if r['ok'] else 'FALHOU'} [{r['grupo']}] {r['nome']} — {r['tempo']}s")
        linhas.append(f"    comando: {r['comando']}")
        linhas.append(f"    app na tela no fim: {r['foco']}")
        for f in r["falas"][-6:]:
            linhas.append(f"    cleitin: {f[:300]}")
        if r["print"]:
            linhas.append(f"    print: {os.path.basename(r['print'])}")
        linhas.append("")
    arq = os.path.join(PASTA, f"relatorio-{agora:%Y-%m-%d-%H%M}.txt")
    with open(arq, "w", encoding="utf-8") as f:
        f.write("\n".join(linhas))
    print(f"\n{ok} de {len(resultados)} testes passaram.")
    print(f"Relatório: {arq}")
    if ok < len(resultados):
        print(f"Prints das falhas: {os.path.join(PASTA, 'falhas')}")
    print("Mande o relatório para o Claude.")


def main():
    ap = argparse.ArgumentParser(description="Testa o CleitinAI no celular pelo cabo USB.")
    ap.add_argument("--sem-instalar", action="store_true", help="não baixa nem instala a versão nova")
    ap.add_argument("--so", choices=list(GRUPOS), help="testa só um grupo")
    ap.add_argument("--config", action="store_true", help="pergunta de novo a playlist, o livro etc.")
    a = ap.parse_args()
    cfg = configurar(a.config)
    preparar(not a.sem_instalar)
    try:
        for nome, f in GRUPOS.items():
            if a.so and nome != a.so:
                continue
            f(cfg)
            print()
    except KeyboardInterrupt:
        print("\nInterrompido.")
    finally:
        sh("svc power stayon false")
        relatorio()


if __name__ == "__main__":
    main()

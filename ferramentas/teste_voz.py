"""Teste da palavra de ativação no CI: fala frases com espeak-ng e vê o que o Vosk (o mesmo modelo do app) entende."""
import json, os, subprocess, sys, tempfile, wave
from vosk import Model, KaldiRecognizer, SetLogLevel

MODELO = sys.argv[1]
SetLogLevel(-1)
model = Model(MODELO)

CANDIDATAS = ["cleitin", "cleiton", "clayton", "kleiton", "claiton", "cleide", "leite", "leitinho", "leiton",
              "deitei", "clinton", "cleitinho", "leitão", "clei", "cleber", "keiti", "deitem", "leitor", "eleito",
              "creiton", "queiton", "quei", "tim", "ton", "time", "deito", "leito", "jarvis", "cleo", "clean"]

def no_vocab(w):
    """Kaldi avisa no stderr quando a palavra da gramática não existe no vocabulário."""
    SetLogLevel(0)
    with tempfile.TemporaryFile() as f:
        antigo = os.dup(2); os.dup2(f.fileno(), 2)
        try:
            KaldiRecognizer(model, 16000, json.dumps([w, "[unk]"]))
        finally:
            os.dup2(antigo, 2); os.close(antigo)
        f.seek(0); log = f.read().decode(errors="ignore")
    SetLogLevel(-1)
    return "missing in vocabulary" not in log and "Ignoring word" not in log

existem = [w for w in CANDIDATAS if no_vocab(w)]
print("No vocabulário:", existem)
print("Fora do vocabulário:", [w for w in CANDIDATAS if w not in existem])

def falar(texto, vel, voz):
    wav = tempfile.mktemp(suffix=".wav")
    subprocess.run(["espeak-ng", "-v", voz, "-s", str(vel), "-w", wav, texto], check=True)
    out = wav + "16.wav"
    subprocess.run(["sox", wav, "-r", "16000", "-c", "1", "-b", "16", out], check=True)
    return out

def reconhecer(wav, gram=None):
    wf = wave.open(wav, "rb")
    rec = KaldiRecognizer(model, 16000, gram) if gram else KaldiRecognizer(model, 16000)
    rec.SetWords(True)
    while True:
        d = wf.readframes(4000)
        if not d: break
        rec.AcceptWaveform(d)
    r = json.loads(rec.FinalResult())
    return r.get("text", ""), [(w["word"], round(w["conf"], 2)) for w in r.get("result", [])]

GRAM = json.dumps(existem + ["[unk]"])
FRASES = ["Cleitin", "Clêitin", "Cleitín", "ei Cleitin", "Cleitin abra o WhatsApp", "Clei tin",
          "deixei o leite na mesa", "o Cleiton chegou ontem", "vamos almoçar agora", "liga a televisão",
          "eu tô cansado hoje", "que horas são", "olha o tempo lá fora", "o Clayton ligou"]
for voz in ["pt-br", "pt-br+m3", "pt-br+f2"]:
    for vel in [140, 175]:
        print(f"\n=== voz {voz} velocidade {vel}")
        for fr in FRASES:
            w = falar(fr, vel, voz)
            livre, _ = reconhecer(w)
            g, pal = reconhecer(w, GRAM)
            print(f"{fr!r:30} livre={livre!r:35} gramática={g!r:30} {pal}")

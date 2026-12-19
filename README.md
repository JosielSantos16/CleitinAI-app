# CleitinAI (app Android)

Assistente estilo Jarvis que **mora no celular**: você fala ou digita, e ele abre apps, mexe nas configurações, cria alarmes, pesquisa, liga, manda WhatsApp e, com um cérebro de IA ligado, faz tarefas de vários passos tocando na tela por você.

Versão para PC (Python + ADB): projeto `CleitinAI`.

## Cleitin TV (Android TV)

App separado (`tv/`, pacote `com.cleitin.tv`) para instalar na TV. Abre já ouvindo pelo microfone do controle;
aperte OK para falar de novo. Sem IA: abrir apps (Netflix, YouTube, Globoplay, Prime Video, Disney+, Max...),
procurar no YouTube/Netflix, volume, pausar/continuar/avançar, voltar, tela inicial, "clica em X", contas e horas.
Download: https://github.com/JosielSantos16/CleitinAI-app/releases/latest/download/CleitinTV.apk

## Testes

- **Frases (automático):** a cada mudança, o GitHub roda `testes/rodar.sh` (cada frase tem que virar o comando certo). Se algum falhar, o APK não sai.
- **No seu celular, pelo cabo USB:** `python3 ferramentas/testar_no_celular.py` instala a versão nova, manda os comandos pelo ADB
  (como se você tivesse falado), confere o app aberto, a música tocando e a tela, mede o tempo e gera um relatório.
  Não testa a voz nem o microfone. Nenhum teste liga de verdade para ninguém.

## Novidades da v1.6 — modo agente mais rápido

- Pedido de várias etapas ("abre o YouTube e pesquisa X") vai direto para o agente, sem a consulta extra de "é comando rápido?".
- O agente termina no mesmo passo da última ação ("fim": true), sem gastar uma volta só para dizer "concluído".

## Novidades da v1.5

- Spotify: "toca a playlist X na minha biblioteca" acha a playlist e agora aperta o play (pelo botão ou tocando na 1ª música).
- "baixa o app X" / "instala o X": abre a Play Store, entra no app certo (pulando anúncios) e toca em Instalar.
- Mais rápido: o agente espera só até a tela mudar (em vez de tempo fixo), digita e pesquisa no mesmo passo, pensa mais curto.
- Escuta melhor: espera mais antes de achar que você parou de falar, usa a frase parcial quando o Google "perde" o fim,
  e mostra o que está ouvindo.
- Modo atento não te ignora mais logo depois do "Cleitin": por 30 s após o nome ou um pedido, tudo que você falar vale.

## Novidades da v1.4 — a "IA própria" (sem internet, sem cota)

- Entende o mesmo pedido dito de jeitos diferentes: troca sinônimos ("bota/põe/quero ouvir" = toca, "zap" = WhatsApp,
  "conteúdo/assunto/parte que fala de" = capítulo) e compara com exemplos ("tá muito escuro aqui" = liga a lanterna).
- Calculadora por voz: contas, porcentagem, raiz, potência, números por extenso; idade pelo ano ou data de nascimento;
  "quantos dias faltam pro natal", "que dia é hoje", "que horas são", "que dia da semana foi...".
- Abre os apps do dia a dia pelo nome falado (bloco de notas, calculadora, calendário, câmera, Chrome, contatos,
  Duolingo, galeria, Gmail, Instagram, LinkedIn, Facebook, TikTok, Tradutor, YouCut...).
- Câmera ("tira uma selfie", "grava um vídeo") e tradutor ("traduz bom dia para inglês", "como se diz obrigado em espanhol").

## Novidades da v1.3

- Porta de teste pelo cabo (só o ADB consegue usar) e script de teste no celular.
- "vai pra tela inicial" agora funciona (antes só "vai para a tela inicial").

## Novidades da v1.1

- Mistral (plano grátis Experiment) entra na fila de cérebros: muito mais cota.
- O modo agente gasta menos cota: manda só as últimas ações e uma versão mais curta da tela.
- Saiu a seção do FreeLLMAPI das Configurações (precisava do notebook ligado).

## Novidades da v1.0

- FreeLLMAPI no notebook como primeiro cérebro da fila (junta a cota grátis de vários provedores); sem o notebook, usa os outros.
- "toca minha playlist X": vai em Sua Biblioteca no Spotify, acha a playlist e dá play.
- Responde mais rápido ao nome (acorda pelo resultado parcial do reconhecedor).
- A versão aparece no topo do app.

## Novidades da v0.9

- Modo Jarvis: voz masculina do celular, mais grave, e respostas formais ("Pois não, senhor"); escolha a voz nas Configurações.
- "Cleitin" funciona com a bolinha ligada ou não (o vigia liga junto com a acessibilidade).
- Modo atento: depois do nome, ele continua ouvindo os próximos pedidos até "encerrar Cleitin"; conversa que não é pedido é ignorada.
- Escuta do nome com dois reconhecedores: acha o nome sozinho no começo da fala e ignora "deixei o leite na mesa".
- "Abra o Acrobat o livro X no capítulo de Y": acha o PDF, acha o capítulo pelo sumário do PDF e abre no Acrobat.
- Spotify: "toque a playlist que eu estava ouvindo" continua de onde parou; "toca minha playlist X" toca a sua playlist.
- Sem IA: "vai pras músicas com a letra C", "desce até X", "vai pro topo/fim", "desce", "sobe", "fecha a tela atual".

## Novidades da v0.8

- "encerra a chamada" (ou só "desliga" durante uma ligação): encerra ligação normal e do WhatsApp, pelo botão na tela ou pela notificação.
- Durante uma ligação o Android não deixa nenhum app ouvir o microfone: a bolinha agora avisa isso e abre a caixa de texto com o botão 📞 Encerrar, em vez de dizer "fim da conversa".
- Opção para ligar no WhatsApp na hora, sem a pergunta "Ligar pra…?" (Configurações).

## Novidades da v0.7

- Visual novo: tela principal e bolinha com a logo (o "C" dourado que fala); a bolinha anima quando ouve, pensa ou age.
- "Cleitin" mais fácil de chamar: diga o nome, espere o **bip** e fale o pedido.
- "liga pra minha mãe" acha o contato mesmo salvo como "Mamãe", "Mainha"... e aceita "Cleitin, ...", "por favor", "você pode ...".
- Pedidos longos ("abra o Acrobat no livro de gramática no capítulo de conjunções") vão inteiros para o modo agente, sem cortar.
- Limite da IA grátis: espera o minuto do Google em vez de desistir, e explica quando é o limite do dia.
- Desde a v0.6 as versões novas instalam por cima (assinatura fixa).

## O que a v0.1 faz

**Comandos rápidos (grátis, sem IA, na hora):**

| Você diz | O que acontece |
|---|---|
| "abre o WhatsApp", "entra no meu Nubank", "abre minha calculadora" | abre o app pelo nome que aparece no celular |
| "Wi-Fi", "vai em bateria", "sobre o telefone" | abre a tela certa das configurações |
| "liga o Wi-Fi", "desativa o Bluetooth" | abre o painel para você tocar (o Android não deixa apps ligarem isso sozinhos) |
| "abre o Instagram e me mostra as mensagens", "abre as inscrições do YouTube", "músicas curtidas do Spotify" | abre direto a parte do app, sem IA |
| "fecha o WhatsApp", "fecha tudo" | fecha o app (ou todos, pelos recentes) |
| "liga a lanterna" | liga/desliga a lanterna |
| "volume 7", "volume 50%", "volume no máximo", "aumenta o volume" | volume de mídia |
| "brilho 50%", "brilho no máximo" | brilho (pede uma permissão na primeira vez) |
| "pausa", "continua", "próxima", "música anterior" | controle de mídia |
| "me acorda às 7", "alarme para 6:30", "timer de 5 minutos" | alarme e timer |
| "anota comprar pão", "ideia: app de ônibus", "lê minhas notas", "apaga a última nota" | notas e caderno de ideias, guardados no Cleitin |
| "marca dentista sexta às 15h", "lembra que tenho prova dia 18/12 às 8h", "o que eu tenho amanhã?" | cria e consulta eventos no calendário, sem abrir a agenda |
| "liga pra minha mãe no WhatsApp", "chamada de vídeo com o João no WhatsApp" | pergunta "Ligar para ... no WhatsApp?" e liga quando você diz "sim" |
| "liga para Maria" | abre o discador com o número (você toca em ligar) |
| "manda mensagem para Maria dizendo chego já" | abre o WhatsApp com a mensagem pronta (você toca em enviar) |
| "toca Mamonas Assassinas no Spotify" | toca direto no Spotify |
| "pesquisa lofi no YouTube", "pesquisa clima amanhã" | YouTube e Google |
| "navega até a rodoviária", "onde fica o shopping" | Google Maps |
| "voltar", "início", "recentes", "notificações", "bloquear tela", "tirar print" | ações do sistema |
| "o que você sabe fazer?" | lista os comandos |

**Bolinha flutuante:** com a acessibilidade ativa, uma bolinha "C" fica por cima de qualquer app. Toque nela e fale, ou **segure para digitar** numa caixinha com teclado: o Cleitin faz o pedido **sem você sair do app em que está** (notas, agenda, volume, lanterna, música...). Arraste para mudar de lugar; o botão "App" da caixinha abre o app. Durante o modo agente, tocar nela para o agente. No **modo conversa** (ligado por padrão), depois de responder ela volta a ouvir sozinha; a conversa acaba num silêncio, com "obrigado"/"valeu"/"pode parar" ou tocando nela.

**Entende do seu jeito (com cérebro ligado):** quando a frase não bate com nenhum comando, o Cleitin faz **uma** pergunta rápida ao cérebro para traduzir: "quero ouvir Legião Urbana" → "toca Legião Urbana no Spotify", "tá muito alto" → "diminui o volume", "some com o WhatsApp" → "fecha o WhatsApp". Só se não houver comando equivalente ele usa o modo agente. Nomes de apps com erro de digitação ("whatsaap") também são reconhecidos.

**Palavra de ativação "Cleitin":** em Configurações → Palavra de ativação. Um reconhecedor **offline** ([Vosk](https://alphacephei.com/vosk/), modelo pequeno em português) fica esperando o nome, só com a tela ligada; quando ouve, a bolinha começa a ouvir no modo conversa. O áudio não sai do celular. O Android mostra uma notificação fixa enquanto o microfone está em uso. As palavras que acordam o Cleitin são configuráveis, e o botão "O que ele ouviu por último" ajuda a descobrir como o Vosk escreve o nome.

**Modo agente (opcional):** qualquer outro pedido vai para um cérebro de IA, que lê a tela, decide a próxima ação e repete (até 15 passos):
- **Automático (recomendado)**: fila de cérebros grátis. Usa o Gemini; quando a cota dele acaba ou ele fica sobrecarregado, passa sozinho para o **Groq** (grátis, sem cartão) e depois para o **Ollama** do notebook. Um cérebro sem cota fica de lado por 15 minutos.
- **Gemini** (nuvem, **grátis**): chave criada em aistudio.google.com com uma conta Google, sem cartão. A cota grátis tem limite diário, e o Google pode usar o conteúdo enviado para melhorar os modelos.
- **Claude** (nuvem): precisa de uma chave da API da Anthropic. Com o Haiku, menos de 1 centavo de dólar por tarefa.
- **Ollama** (grátis): roda no notebook e o celular acessa pelo Wi-Fi.

**Segurança:** o agente **nunca** toca em botões como enviar, pagar, comprar, excluir, confirmar ou Pix, nunca aperta Enter em apps de mensagem e nunca digita em campos de senha. Nesses casos ele para e pede para você terminar.

## Instalar

1. No celular, abra a página **Releases** deste repositório e baixe o `CleitinAI.apk` mais recente.
2. Abra o arquivo. Se o Android pedir, permita "instalar apps desta fonte".
3. Abra o CleitinAI e toque em **Ativar acessibilidade**.
   - Se aparecer **"Configuração restrita"**: Configurações → Aplicativos → CleitinAI → ⋮ (três pontinhos) → **Permitir configurações restritas**. Depois ative de novo.
4. Toque em **Dar permissões** (microfone, contatos e agenda).
5. (Opcional) **Configurações** do app → escolha o cérebro.
6. (Opcional, estilo Jarvis) Configurações do celular → Aplicativos → Aplicativos padrão → **App de assistente digital** → CleitinAI. Assim, segurar o botão lateral/início abre o Cleitin já ouvindo.

## Como funciona

```
MainActivity     tela de conversa (texto e voz), fala as respostas
Regras           comandos rápidos (regex sobre o texto sem acento)
CleitinService   serviço de acessibilidade: lê a tela e toca/digita/rola
Agente           ciclo do modo agente + travas de segurança
Cerebro*         Claude (API da Anthropic) ou Ollama (HTTP na rede local)
ConfigActivity   escolha do cérebro, chave, IP do Ollama, voz
```

O APK é compilado pelo **GitHub Actions** a cada push na `main` (`.github/workflows/gerar-apk.yml`) e publicado na página de Releases.

## Privacidade

- A chave da API e as configurações ficam só no celular.
- Contatos são lidos na hora do pedido e não são salvos.
- Com o cérebro Claude, o texto da tela atual é enviado à API da Anthropic a cada passo do agente. Com o Ollama, tudo fica na sua rede.

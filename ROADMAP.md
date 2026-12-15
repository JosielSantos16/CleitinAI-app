# Roadmap do CleitinAI

## Visão: um Cleitin para cada pessoa
Como o Pou, cada pessoa tem o *seu* Cleitin: ele nasce sabendo pouco e vai aprendendo o jeito, os apelidos, as rotinas e os hábitos do dono. Cada um escolhe o nome e a aparência, e o Cleitin "cresce" conforme é ensinado. O da mãe fala devagar e ensina passo a passo; o do dev é técnico e direto. Tudo que ele aprende fica no celular da pessoa.

Ideias escolhidas para as próximas versões, em ordem de chegada (não de prioridade).

## Escolhidas
- [ ] **Aprender com o agente**: quando o modo agente conclui uma tarefa, gravar a sequência de passos e transformá-la num comando rápido (instantâneo e grátis da segunda vez em diante).
- [x] **Bolinha flutuante**: botão do Cleitin por cima de qualquer app para falar, ver o que o agente está fazendo e confirmar ações sensíveis ("Posso tocar em Enviar?").
- [ ] **Ligar e desligar de verdade**: abrir o painel (Wi-Fi, Bluetooth, NFC...) e tocar no botão pela acessibilidade, conferindo o estado depois.
- [ ] **Apelidos**: "mãe", "amor", "chefe" apontando para contatos.
- [x] **Agenda**: "o que eu tenho amanhã?", "marca reunião sexta às 15h".
- [x] **Notas por voz**: "anota: comprar pão", "o que eu anotei?".
- [ ] **Detector de golpe**: avisar sobre links suspeitos em mensagens e notificações.
- [ ] **Celular ↔ notebook**: comandos do celular executados no PC pela versão Python ("abre o VS Code no notebook").
- [ ] **Vários comandos numa frase**: "liga a lanterna e põe o volume em 5" executa os dois sem IA.
- [ ] **Desfaz**: volta a última mudança (volume, brilho, alarme...).
- [x] **Entende erros**: "abre o spotfy" → Spotify; pergunta "você quis dizer...?" quando não tem certeza.
- [ ] **Aprende hábitos**: sugere ações com base no horário e no uso ("toda noite às 22h você abre o Spotify").
- [ ] **Contas e conversões**: "quanto é 15% de 230?", "100 dólares em reais".
- [ ] **Achar coisas**: "mostra as fotos de ontem", "acha o PDF do boleto".
- [ ] **Cadê o celular**: do notebook, faz o celular tocar alto mesmo no silencioso.
- [ ] **Resumo de notificações**: "resume o que chegou nos grupos".
- [ ] **"O que é isso?"**: tira uma foto com a câmera e o cérebro (com visão) descreve o que vê.
- [ ] **Explicar a tela**: "o que significa essa configuração?" lê a tela atual e explica em português simples.
- [ ] **Notícias**: "notícias de tecnologia de hoje" lê as manchetes em voz alta.
- [ ] **Controlar a TV**: mandar YouTube e músicas para a TV (Chromecast/smart TV).
- [ ] **Modo emprestado**: por X minutos, bloqueia apps escolhidos (WhatsApp, banco, galeria) voltando para a tela inicial.
- [x] **Caderno de ideias**: "Cleitin, ideia: ..." anota na hora (voz ou texto, um toque no widget ou no botão lateral), separado das outras notas; "lê minhas ideias", "ideias dessa semana".
- [ ] **"Onde eu guardei?"**: "guardei o carregador na gaveta da cozinha" → depois "cadê o carregador?" responde onde e quando.
- [ ] **Lembrete por contexto**: "me lembra de comprar pão quando eu sair de casa" (saiu do Wi-Fi de casa) ou "quando eu conectar no carro" (Bluetooth).
- [ ] **Ensinar comando**: tela para criar comandos próprios sem programar ("hora do treino" → volume 15, abre o Spotify, timer de 1 hora).

## Feito
- [x] v0.3: "fecha o app" e "fecha tudo", nomes com erro de digitação, intérprete com o cérebro (entende frases do seu jeito), modo conversa, correções de voz.
- [x] v0.2: bolinha flutuante com voz (sem sair do app atual), notas e ideias, agenda (criar e consultar eventos), botão de permissões.
- [x] v0.1.2: tela respeita as barras do sistema; "toca X no Spotify".
- [x] v0.1: comandos rápidos, voz, serviço de acessibilidade, modo agente com Claude ou Ollama, travas de segurança, APK pelo GitHub Actions.

#!/usr/bin/env bash
# Testes de frases do CleitinAI (sem celular): cada frase tem que virar o comando certo.
# Uso: testes/rodar.sh caminho/do/android.jar
set -u
cd "$(dirname "$0")/.."
JAR="${1:?passe o android.jar}"
OUT=$(mktemp -d)
javac -nowarn -encoding UTF-8 -d "$OUT" -cp "$JAR" $(find testes/stubs -name '*.java') app/src/main/java/com/cleitin/ai/*.java \
  testes/*.java testes/com/cleitin/ai/*.java 2>&1 | grep -v "^Note:" && true
# app da TV (pacote com.cleitin.tv)
javac -nowarn -encoding UTF-8 -d "$OUT" -cp "$JAR" tv/src/main/java/com/cleitin/tv/*.java testes/com/cleitin/tv/*.java 2>&1 | grep -v "^Note:" && true
falhou=0
for f in testes/*.java testes/com/cleitin/ai/*.java testes/com/cleitin/tv/*.java; do
  nome=$(basename "$f" .java)
  pkg=""; [[ "$f" == testes/com/cleitin/ai/* ]] && pkg="com.cleitin.ai."; [[ "$f" == testes/com/cleitin/tv/* ]] && pkg="com.cleitin.tv."
  saida=$(java -cp "$OUT:$JAR" "$pkg$nome" 2>&1 | grep -v "Picked up")
  if echo "$saida" | grep -qE "FALHA|Exception|Error:"; then
    echo "❌ $nome"; echo "$saida" | grep -E "FALHA|Exception|Error:" | head -10; falhou=1
  else
    echo "✅ $nome"
  fi
done
exit $falhou

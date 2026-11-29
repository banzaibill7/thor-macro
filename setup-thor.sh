#!/data/data/com.termux/files/usr/bin/bash
# Configura o rish (Shizuku no Termux) e instala o atalho "limpar-apps".
# Uso no Termux:  bash ~/storage/downloads/setup-thor.sh
set -e

DL="$HOME/storage/downloads"
if [ ! -d "$DL" ]; then
  echo "ERRO: rode 'termux-setup-storage' primeiro e permita o acesso."
  exit 1
fi

DEX=$(find "$DL" -maxdepth 3 -name rish_shizuku.dex 2>/dev/null | head -n1)
if [ -z "$DEX" ]; then
  echo "ERRO: arquivos do rish nao encontrados em Download."
  echo "No Shizuku: 'Usar o Shizuku em apps de terminal' > 'Exportar arquivos' > pasta Download."
  exit 1
fi
RISH_DIR=$(dirname "$DEX")

cp "$RISH_DIR/rish" "$RISH_DIR/rish_shizuku.dex" "$PREFIX/bin/"
sed -i 's/"PKG"/"com.termux"/' "$PREFIX/bin/rish"
chmod 755 "$PREFIX/bin/rish"
chmod 444 "$PREFIX/bin/rish_shizuku.dex"
echo "rish instalado."

mkdir -p "$HOME/.shortcuts/tasks"
cp "$DL/limpar-apps.sh" "$HOME/.shortcuts/tasks/limpar-apps"
sed -i 's/\r$//' "$HOME/.shortcuts/tasks/limpar-apps"
chmod 755 "$HOME/.shortcuts/tasks/limpar-apps"
echo "Atalho instalado em ~/.shortcuts/tasks/limpar-apps"

echo "Testando o Shizuku (aceite a permissao se aparecer)..."
rish -c id
echo "Pronto! Se apareceu 'uid=2000(shell)', esta tudo funcionando."

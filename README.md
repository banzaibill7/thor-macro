# Thor Macro Launcher

Launcher estilo Game Boy para usar o AYN Thor só com a **tela de baixo**.

| Aba | O que faz |
|---|---|
| **APPS** | Grade de apps, filtro por letra e favoritos (sem precisar de teclado). Segure um app (ou aperte X/Y) para: favoritar, fechar, info, desinstalar. |
| **ABERTOS** | Gerenciador de tarefas: mostra os apps abertos e em qual tela estão. **IR**, **MOVER** (traz da tela de cima para a de baixo), **X** (fecha) e **FECHAR TODOS**. |
| **AJUSTES** | Wi-Fi, Bluetooth, girar tela, modo avião, brilho, volume e atalhos para as Configurações. |
| **AVISOS** | Central de notificações: abrir, dispensar, limpar tudo. |
| **SISTEMA** | Status do Shizuku, ligar depuração sem fio, configurar permissões, barra flutuante, launcher padrão, desligar/reiniciar. |

**Barra flutuante** (opcional): ◀ Voltar · ⌂ Launcher · ☰ Abertos · ▣ Captura da tela de baixo. Arraste pelo `::`; toque no `::` para recolher.

Controles: **L1/R1** trocam de aba, D-pad navega, **A** confirma, **B** volta.

---

## 1. Compilar no GitHub

1. Crie uma conta em https://github.com e um repositório novo (ex.: `thor-macro`).
2. Na página do repositório: **Add file → Upload files**. Arraste **todo o conteúdo** da pasta `Thor Macro`
   (incluindo a pasta `.github`, a pasta `ThorLauncher` e o `.gitignore`) e clique em **Commit changes**.
   > Se a pasta `.github` não subir, crie o arquivo manualmente: **Add file → Create new file**, nome
   > `.github/workflows/build.yml`, e cole o conteúdo do arquivo local.
3. Abra a aba **Actions**: o build roda sozinho (3–6 min).
4. Quando terminar, vá em **Releases** (lado direito da página inicial) e baixe `ThorMacroLauncher.apk`.
   Se o repositório for privado, você precisa estar logado no navegador para baixar.

Cada novo envio de arquivos gera uma nova versão que instala **por cima** da anterior.

## 2. Instalar e configurar no Thor

1. Instale o APK (permita "instalar apps desconhecidos" para o navegador/gerenciador de arquivos).
2. Abra o **Thor Macro** pela gaveta de apps da tela de baixo **antes** de torná-lo padrão, para testar.
3. Com o Shizuku ativo: aba **SISTEMA → AUTORIZAR** (se a janela não aparecer, autorize o Thor Macro
   dentro do app Shizuku) e depois **CONFIGURAR PERMISSÕES**. Isso libera, de uma vez:
   brilho/rotação, barra flutuante, acesso às notificações e o botão de depuração sem fio.
4. (Opcional) **SISTEMA → DEFINIR LAUNCHER PADRÃO** e escolha *Thor Macro*. A tela de cima recebe uma
   Home "fantasma" que sempre manda o launcher para a tela de baixo.
5. (Opcional) Ligue a **BARRA FLUTUANTE**.

### Depois de reiniciar o aparelho
O Shizuku para no reboot. Na aba **SISTEMA**:
1. **LIGAR DEPURAÇÃO SEM FIO** (funciona sem a janela invisível se a rede já foi marcada como "sempre permitir").
2. **ABRIR SHIZUKU** → **Iniciar**.

Dica: as versões recentes do Shizuku têm a opção "Iniciar na inicialização (ADB sem fio)". O botão
CONFIGURAR PERMISSÕES já concede ao Shizuku a permissão que essa opção precisa.

## Observações
- **Brilho**: o Thor pode usar uma chave separada para o brilho da tela de baixo. Em **AJUSTES → CHAVE DO
  BRILHO** você vê as chaves existentes e escolhe qual o slider controla.
- Sem Shizuku funcionam: grade de apps, volume, notificações (após dar acesso) e atalhos. O resto precisa dele.
- Se o launcher padrão der problema, abra **SISTEMA → DEFINIR LAUNCHER PADRÃO** e volte ao launcher da AYN.
- Os scripts `limpar-apps.sh` / `setup-thor.sh` (Termux) continuam funcionando independentemente.

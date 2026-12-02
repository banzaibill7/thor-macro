# Thor Macro Launcher

Launcher Android e **frontend completo de emulação** construído sob medida para usar o **AYN Thor** apenas com a **tela de baixo** — combinando estética moderna **PS5 × Nintendo Switch Online × Frutiger Aero** com foco total em navegação por controle, desempenho e recursos úteis durante a jogatina.

---

## O que o Thor Macro Launcher faz

### Frontend de Emulação Completo
- **Carrossel 3D esférico de plataformas**: orbes circulares coloridos e nítidos com logos oficiais redesenhados em alta definição, animação suave de levitação no orbe selecionado e cursor *Outer Glow* giratório.
- **Mosaico de jogos estilo Nintendo Switch Online**: capas grudadas em grade assimétrica com proporção natural, *fade* real por transparência atrás do cabeçalho superior e da dock inferior, navegação D-pad determinística que alcança 100% da biblioteca e salto rápido por letra (`LT` / `RT`).
- **24+ plataformas suportadas**: NES, SNES, N64, GameCube, Wii, Wii U, Switch, GB, GBC, GBA, NDS, 3DS, Master System, Mega Drive, Game Gear, Sega Saturn, Dreamcast, PS1, PS2, PS3, PSP, PC Engine, Neo Geo e Arcade.
- **Amplo suporte a emuladores**: RetroArch (com detecção automática de cores instalados), Dolphin, NetherSX2, PPSSPP, Azahar/Citra, MelonDS, Drastic, Cemu, Eden/Sudachi, Flycast, DuckStation, M64Plus FZ, **Joey64** (N64), entre outros — com escolha de emulador padrão por plataforma ou individual por jogo.
- **Scraper integrado ao SteamGridDB**:
  - Download em lote de capas, banners e logos transparentes por plataforma.
  - **Seletor visual de capas** por jogo com pré-visualização em grade e **busca manual por nome** caso o resultado automático não seja o desejado.

### Game Companion (Sobreposição durante os jogos)
Ao abrir um jogo pelas Plataformas ou por Jogos Android, uma discreta meia-esfera **`M`** aparece encostada na borda direita da tela (opacidade reduzida em repouso, acende ao tocar) com duas ferramentas integradas:
- **Tradução em Tempo Real (Google ML Kit — 100% offline)**:
  - Captura a tela do jogo via Shizuku, reconhece textos em inglês ou japonês (modo `Auto`, `EN` ou `JP`) e sobrepõe caixas traduzidas para o português diretamente em cima do texto original.
  - **Modo `Auto` sem piscadas**: monitora a tela a cada 1 segundo e mantém a tradução atual visível sem piscar até a imagem do jogo realmente mudar.
- **Guia / Detonado nativo (GameFAQs)**:
  - Busca nativa de jogos no GameFAQs com plataformas disponíveis, listagem de guias e leitor em texto limpo com ajuste de fonte (`A-` / `A+`).
  - **Cache offline local** e memória automática de progresso de leitura (`%`), com suporte a verificação manual em WebView quando o site solicitar.

### Launcher completo para tela inferior
| Aba | O que faz |
|---|---|
| **Home** | 3 sub-abas indicadas por 3 bolinhas no topo (`LT` / `RT` ou toque): **Plataformas** (emulação), **Jogos Android** (grade limpa de capas) e **Apps Android**. |
| **Tasks** | Gerenciador de tarefas: lista os apps abertos indicando em qual tela estão, com botão grande `✕` para fechar, **IR**, **MOVER** (traz da tela de cima para a de baixo) e **FECHAR TODOS**. |
| **Configs** | Organizada em categorias limpas com cartões de vidro e chaves deslizantes estilo Android/iOS: **Conectividade** (Wi-Fi com SSID, Bluetooth, Modo Avião), **Tela e Som** (brilho e volume dedicados da tela de baixo/fone, rotação), **Launcher** (barra flutuante, auto-mover apps, sons da interface, animações da interface), **Scraper**, **Shizuku e Permissões**, **Android** e **Energia**. |
| **Avisos** | Central de notificações (toque no título no topo ou aperte `X`): abrir, dispensar ou limpar todas. |

### Acabamento, Áudio e Performance
- **Fundo animado estilo PS3/PSP XMB**: ondas translúcidas suaves que se desligam automaticamente ao entrar no mosaico de jogos para poupar CPU/GPU.
- **Sons da interface (PS5 × Wii U)**: toques sintetizados confortáveis para navegação, seleção, voltar e troca de abas (com toggle liga/desliga).
- **Modo leve para aparelhos mais fracos**: toggle **Animações da interface** em *Configs → Launcher* que desliga imediatamente ondas do fundo, flutuação dos orbes e rotação do brilho do cursor.
- **Estabilidade com bloqueio de tela**: o roteamento da Home ignora tela desligada/bloqueada para nunca fechar ou tirar o foco do jogo ao bloquear o aparelho.

---

## Controles

| Botão | Ação |
|---|---|
| **D-Pad / Analógico** | Navega pelos orbes, mosaico, listas e configurações |
| **B** (ou toque) | Confirmar / abrir jogo ou opção |
| **A** | Voltar / fechar plataforma aberta |
| **Y** (ou segurar) | Menu rápido do console ou jogo (emulador, capas, pastas) |
| **X** (ou toque no título) | Abrir / fechar central de **Avisos** |
| **L1 / R1** (ou botões `L` / `R` na dock) | Alternar entre **Home**, **Tasks** e **Configs** |
| **LT / RT** | Trocar sub-abas na Home · Saltar por letra dentro do mosaico |
| **SELECT** | Editar plataformas ativas, jogos Android ou opções da plataforma aberta |

---

## Instalação e Configuração no Thor

1. Baixe o APK mais recente na aba **[Releases](https://github.com/banzaibill7/thor-macro/releases)** (`ThorMacroLauncher-v1.1.0.apk`).
2. Instale o APK (habilite "Instalar apps desconhecidos" se solicitado).
3. Abra o **Thor Macro** pela gaveta de apps da tela de baixo para testar antes de defini-lo como padrão.
4. Com o **Shizuku** ativo: vá em **Configs → Shizuku e Permissões → AUTORIZAR** (ou autorize dentro do app Shizuku) e depois toque em **Configurar permissões**. Isso concede de uma vez:
   - Brilho e rotação da tela de baixo
   - Acesso a arquivos (ROMs interno/microSD)
   - Barra flutuante (*Game Companion*) e capturas de tela para tradução
   - Acesso às notificações e depuração sem fio
5. *(Opcional)* Em **Configs → Launcher → Definir launcher padrão**, escolha *Thor Macro*. A tela de cima recebe uma Home invisível que sempre redireciona o launcher para a tela de baixo.
6. *(Opcional)* Em **Configs → Scraper (SteamGridDB)**, cole sua API Key gratuita do SteamGridDB e toque em **TESTAR CHAVE** para baixar capas automaticamente.

### Depois de reiniciar o aparelho
O Shizuku para ao reiniciar. Em **Configs → Shizuku e Permissões**:
1. Toque em **Ligar depuração sem fio**.
2. Toque em **ABRIR SHIZUKU → Iniciar**.

> **Dica**: o botão *Configurar permissões* já libera a permissão necessária para a opção *"Iniciar na inicialização (ADB sem fio)"* das versões recentes do Shizuku.

---

## Observações
- Sem Shizuku continuam funcionando: frontend de plataformas e jogos, grade de apps, volume, notificações (após conceder acesso), scraper de capas, leitor de guias e atalhos. Recursos de sistema (brilho da tela de baixo, mover tarefas, tradução por captura de tela e energia) dependem do Shizuku.
- Se precisar voltar ao launcher original da AYN, abra **Configs → Launcher → Definir launcher padrão**.
- Os scripts `limpar-apps.sh` e `setup-thor.sh` (Termux) continuam funcionando de forma independente.

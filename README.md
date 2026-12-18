# Orb

Launcher Android e **frontend completo de emulação** com estética **Y2K Frutiger Aero (*Crystal Glass*)** — projetado para múltiplos formatos de tela Android (`1:1`, `4:3`, `3:2`, `5:3`, `16:9`, `20:9`, `21:9`), navegação fluida por controle ou toque, integração com **RetroAchievements**, **SteamGridDB** e **Game Companion** offline.

---

## O que o Orb faz

### Estética Y2K Frutiger Aero (Modo Claro e Modo Escuro *Noturno*)
- **7 temas de fundo em *Configs → Aparência***: *Crystal* (padrão), *Lavanda*, *Noturno*, *Solar*, *Pérola*, *Coral* e *Menta*.
- **Interface adaptativa Clara & Escura**: ao ativar o tema **Noturno**, toda a interface (dock inferior, pílula seletora, botão `START`, cards, botões, switches, sliders, diálogos e campos de texto) alterna instantaneamente para **vidro fumê azul-meia-noite** com contraste confortável.
- **Cenário cristalino animado**: espelho d'água em perspectiva com ripples de luz, *lens flare* em 3 etapas, mini-bolhas contínuas e fonte **Exo 2**.
- **Cursor de feixe de luz aberto**: feixe luminoso em degradê ciano/violeta com *Outer Glow* que gira suavemente em volta dos orbes, capas e botões sem fechar em linha rígida.
- **Tela cheia imersiva**: oculta automaticamente a barra de status e a barra de navegação do Android dentro do app.

### Frontend de Emulação Completo
- **Carrossel 3D esférico de plataformas**: bolhas de cristal translúcidas iluminadas pelo canto superior esquerdo, com logos minimalistas colorizados na cor de cada bolha em acabamento perolado luminoso com reflexos, animação suave de flutuação e reflexo dinâmico no espelho d'água.
- **Fixar jogo no Menu**: pelo menu rápido (`Y` ou segurar) em qualquer jogo, é possível fixá-lo em primeiro lugar no carrossel de plataformas como um orbe próprio com sua capa.
- **Mosaico de jogos estilo Nintendo Switch Online**: capas em grade adaptativa ocupando quase toda a tela (com dock oculta automaticamente), cabeçalho unificado na barra superior (`< Título do Jogo · [CPU] Emulador`), *fade* real por transparência nas bordas e salto rápido por letra (`LT` / `RT`).
- **24+ plataformas suportadas**: NES, SNES, N64, GameCube, Wii, Wii U, Switch, GB, GBC, GBA, NDS, 3DS, Master System, Mega Drive, Game Gear, Sega Saturn, Dreamcast, PS1, PS2, PS3, PSP, PC Engine, Neo Geo, Arcade e mais.
- **Amplo suporte a emuladores**: RetroArch (detecção automática de cores), Dolphin, NetherSX2, PPSSPP, **Azahar / Azahar RF** (3DS), Citra, MelonDS, DraStic, Cemu, Eden/Sudachi, Flycast, DuckStation, M64Plus FZ, **Joey64** (N64), entre outros — configurável por plataforma ou por jogo.
- **Scraper integrado ao SteamGridDB**: download em lote por sistema (seleção limpa em grade de 3 colunas com chaves deslizantes), seletor visual de capas e busca manual por nome.

### RetroAchievements Integrado
- Aba dedicada na dock inferior (ícone de troféu) que exibe tudo em tela única sem rolagem:
  - **Perfil**: orbe de cristal com o avatar do usuário, nome e status/*Rich Presence*.
  - **Últimos Jogos**: faixa horizontal com capas arredondadas e progresso de conquistas.
  - **Últimos Achievements**: conquistas recentes com destaque para modo Hardcore.
  - **Estatísticas**: pontuação Hardcore, RetroPoints, Softcore, Rank global e total de jogos.

### Game Companion (Sobreposição opcional durante os jogos)
- Controlado pelo toggle **Barra flutuante** em *Configs → Launcher*: quando ligado, exibe automaticamente o botão flutuante discreto apenas enquanto um jogo está aberto (nunca aparece sobre o frontend); quando desligado, nada é exibido.
- **Guia / Detonado nativo (GameFAQs)**: busca nativa de jogos e guias, leitor em texto limpo com ajuste de fonte (`A-` / `A+`), cache offline local e memória automática de progresso (`%`).
- **Tradução em Tempo Real (Google ML Kit — 100% offline, via Modo Avançado/Shizuku)**: captura a tela do jogo, reconhece inglês ou japonês (`Auto`, `EN`, `JP`) e sobrepõe a tradução em português, com modo `Auto` sem piscadas.

### Organização das Abas
| Aba / Acesso | O que faz |
|---|---|
| **Home** (Casinha) | 2 sub-abas indicadas pelas bolinhas luminosas no topo (`LT` / `RT` ou toque): **Plataformas** (emulação) e **Jogos Android**. |
| **RetroAchievements** (Troféu) | Painel completo da sua conta RetroAchievements em tela única. |
| **Apps** (Android) | Grade limpa de aplicativos Android com ícones arredondados e foco animado. |
| **Tasks** *(Modo Avançado)* | Gerenciador de tarefas via Shizuku: visualizar, focar, mover entre telas e fechar apps. |
| **Configs** (`START` ou engrenagem) | Categorias em cards de vidro com chaves deslizantes: **Aparência**, **Tela e Som**, **Launcher** (barra flutuante, sons, animações, **Modo avançado**, launcher padrão), **Scraper (SteamGridDB)**, **Android** e *(no Modo Avançado)* **Conectividade**, **Shizuku e Permissões** e **Energia**. |

### Desempenho e APK Otimizado (~26 MB)
- **Compatível com Android 8.0+ (`minSdk 26`)**: testado em **Retroid Pocket Classic**, **AYN Thor**, **RG Rotate**, **Samsung Galaxy S23** e **Xiaomi Mi 8 Lite**.
- **Modo Avançado opcional**: recursos dependentes de Shizuku ficam ocultos por padrão para uma experiência limpa em qualquer aparelho.
- **Modo leve**: toggle *Animações da interface* para aparelhos mais modestos.
- **APK leve (~26 MB)**: otimizado com R8, remoção de assets/ABIs de PC não utilizados e compressão de bibliotecas nativas extraídas na instalação.

---

## Controles

| Botão | Ação |
|---|---|
| **D-Pad / Analógico** | Navega pelos orbes, mosaico, grades, cards e configurações |
| **B** (ou toque) | Confirmar / abrir jogo ou opção |
| **A** | Voltar / sair do mosaico da plataforma |
| **Y** (ou segurar) | Menu rápido do console ou jogo (emulador, capas, fixar no menu, pastas) |
| **START** (ou engrenagem) | Abrir / fechar **Configs** |
| **L1 / R1** | Alternar entre as abas da dock inferior |
| **LT / RT** | Trocar sub-abas na Home · Saltar por letra dentro do mosaico |
| **SELECT** | Editar plataformas ativas, jogos Android ou opções da plataforma aberta |

---

## Instalação

1. Baixe o APK mais recente na aba **[Releases](https://github.com/banzaibill7/thor-macro/releases)** (`Orb-v1.3.apk`).
2. Instale o APK (habilite "Instalar apps desconhecidos" se solicitado).
3. Abra o **Orb**, aperte `SELECT` para habilitar suas plataformas e aponte suas pastas de ROMs (armazenamento interno ou microSD).
4. *(Opcional)* Conecte sua conta em **RetroAchievements** e sua chave gratuita do **SteamGridDB** em **Configs → Scraper**.
5. *(Opcional — Shizuku)* Ative **Modo avançado** em **Configs → Launcher** para liberar Tasks, conectividade rápida, energia, controle de tela dupla no AYN Thor e tradução simultânea por captura de tela.

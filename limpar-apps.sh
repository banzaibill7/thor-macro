#!/data/data/com.termux/files/usr/bin/bash
# Fecha os apps em segundo plano do AYN Thor usando o Shizuku (rish).
# Encerra os apps que estao na lista de Recentes, exceto os protegidos abaixo,
# e depois mata os processos em cache restantes.

rish -c '
# Apps que NUNCA devem ser fechados (separe por espaco).
# Adicione aqui outros pacotes que voce queira manter abertos.
KEEP="moe.shizuku.privileged.api com.termux com.termux.widget com.android.systemui"

# Launcher e teclado atuais tambem ficam protegidos.
LAUNCHER=$(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -n1 | cut -d/ -f1)
IME=$(settings get secure default_input_method | cut -d/ -f1)

N=0
for p in $(dumpsys activity recents | grep -oE "realActivity=\{?[^/ ]+" | sed "s/.*[={]//" | sort -u); do
  case " $KEEP $LAUNCHER $IME " in *" $p "*) continue;; esac
  am force-stop "$p" && N=$((N+1))
done

am kill-all

cmd notification post -t "Thor" limpar-apps "$N app(s) fechado(s)" >/dev/null 2>&1 || true
'

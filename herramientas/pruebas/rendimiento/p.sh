# p.sh: graba 10 s de perfil y lo resume
cd /tmp/cli; export DISPLAY=:77; n=$(ls debug/profiling/*.zip 2>/dev/null | wc -l)
xdotool keydown F3; sleep 0.2; xdotool key l; sleep 0.2; xdotool keyup F3
for i in $(seq 40); do sleep 1; [ $(ls debug/profiling/*.zip 2>/dev/null | wc -l) -gt $n ] && break; done; sleep 1
python3 /tmp/h/prof.py "$(ls -t debug/profiling/*.zip | head -1)" "$@"

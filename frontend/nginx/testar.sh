#!/usr/bin/env bash
# Confere a imagem do nginx sem a API, que responde 502: hosts, cabeçalhos, log e configuração inválida.
# Uso: bash frontend/nginx/testar.sh <imagem local> [imagem construída com o provedor em https]
set -u

imagem=${1:?informe a imagem}
imagem_https=${2:-}
nome="nginx-teste-$$"
falhas=0
trap 'docker rm -f "$nome" "$nome-https" >/dev/null 2>&1; docker network rm "$nome" >/dev/null 2>&1' EXIT
# Em uma rede criada, como no Compose, o DNS do Docker responde em 127.0.0.11.
docker network create "$nome" >/dev/null || exit 1

conferir() { # descrição, texto, expressão regular esperada
    if grep -qE -- "$3" <<<"$2"; then echo "ok    $1"; else echo "FALHA $1: esperado /$3/ em: $2"; falhas=$((falhas + 1)); fi
}
recusar() { # descrição, texto, expressão regular proibida
    if grep -qE -- "$3" <<<"$2"; then echo "FALHA $1: não esperado /$3/ em: $2"; falhas=$((falhas + 1)); else echo "ok    $1"; fi
}
subir() { # contêiner, argumentos do docker run
    local conteiner=$1; shift
    docker run -d --name "$conteiner" --network "$nome" -p 127.0.0.1::8080 "$@" >/dev/null || exit 1
    porta=$(docker port "$conteiner" 8080 | head -n 1); porta=${porta##*:}
    for _ in $(seq 40); do
        curl -s -o /dev/null -H "Host: $host" "http://127.0.0.1:$porta/app/" && return
        sleep 0.25
    done
    docker logs "$conteiner"; echo "FALHA $conteiner não subiu"; exit 1
}
pedir() { curl -s -m 10 -i -H "Host: $host" -A agente-secreto -e 'https://origem.example/caminho-secreto' "$@"; }
invalida() { # descrição, variáveis
    local descricao=$1 saida; shift
    saida=$(timeout 20 docker run --rm --network "$nome" "$@" "$imagem" 2>&1)
    conferir "recusa $descricao" "$saida" 'Configuração inválida'
}

host=localhost:8080
subir "$nome" "$imagem"
app=$(pedir "http://127.0.0.1:$porta/app/")
conferir 'React em /app/' "$app" '^HTTP/1.1 200'
conferir 'CSP' "$app" "^Content-Security-Policy: default-src 'none'; script-src 'self'; .*frame-ancestors 'self'"
recusar 'sem HSTS em http' "$app" 'Strict-Transport-Security'
pedir "http://127.0.0.1:$porta/codigo1" -H 'X-Forwarded-For: 203.0.113.77' >/dev/null
pedir "http://127.0.0.1:$porta/app/?code=segredo" >/dev/null
curl -s -m 10 -o /dev/null -H 'Host: outro.example' "http://127.0.0.1:$porta/"
conferir 'outro host tem a conexão fechada' "$?" '^52$'
sleep 0.5
log=$(docker logs "$nome" 2>&1)
conferir 'link curto com IP truncado, sem User-Agent nem Referer' "$log" '^[0-9]+\.[0-9]+\.[0-9]+\.0 - - \[.*"GET /codigo1 HTTP/1.1" 502 [0-9]+ "-" "-"$'
recusar 'IP forjado, código de autorização e caminho do Referer fora do log' "$log" '203\.0\.113|segredo|caminho-secreto'

if [ -n "$imagem_https" ]; then
    host=s.example
    # A rede do Docker faz o papel do proxy que termina o TLS.
    rede=$(docker network inspect -f '{{(index .IPAM.Config 0).Subnet}}' "$nome")
    subir "$nome-https" -e PUBLIC_URL=https://s.example -e TRUSTED_PROXIES="$rede" "$imagem_https"
    conferir 'HSTS em https' "$(pedir "http://127.0.0.1:$porta/app/")" '^Strict-Transport-Security: max-age=31536000'
    pedir "http://127.0.0.1:$porta/api/x" -H 'X-Forwarded-For: 203.0.113.77' >/dev/null
    pedir "http://127.0.0.1:$porta/codigo2" -H 'X-Forwarded-For: 203.0.113.77' >/dev/null
    sleep 0.5
    log=$(docker logs "$nome-https" 2>&1)
    conferir 'IP real do proxy confiável em /api/' "$log" '^203\.0\.113\.77 .*"GET /api/x '
    conferir 'IP real truncado no link curto' "$log" '^203\.0\.113\.0 .*"GET /codigo2 '
fi

invalida 'PUBLIC_URL vazia' -e PUBLIC_URL=
invalida 'PUBLIC_URL com caminho' -e PUBLIC_URL=http://s.example/app
invalida 'https sem TRUSTED_PROXIES' -e PUBLIC_URL=https://s.example
invalida 'rede confiável ampla demais' -e TRUSTED_PROXIES=0.0.0.0/0

[ "$falhas" -eq 0 ] || { echo "$falhas falha(s)"; exit 1; }

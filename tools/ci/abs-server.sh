#!/usr/bin/env bash
# A throwaway Audiobookshelf server for the tests (fork_server.yml), with generated books.
#   abs-server.sh library              generates the books
#   abs-server.sh start <version>      starts that version on http://localhost:13378 (or $ABS_PORT), same data
#   abs-server.sh setup                first start: creates the account and the library
#   abs-server.sh tokens               signs in as an app does, prints the three tokens
# Data in $ABS_DIR. The account only exists in this server.
set -euo pipefail

dir="${ABS_DIR:-$PWD/abs-data}"
port="${ABS_PORT:-13378}"
url="http://localhost:$port"
user="lisio"
password="lisio-test-server"

sign_in() {
  curl -sf -X POST "$url/login" -H 'Content-Type: application/json' -H 'x-return-tokens: true' \
    -d "{\"username\":\"$user\",\"password\":\"$password\"}"
}

# book <folder> <title> <author> <chapters> <seconds per chapter>
book() {
  local folder="$dir/audiobooks/$1" title="$2" author="$3" chapters="$4" seconds="$5" total i
  total=$((chapters * seconds))
  mkdir -p "$folder"
  {
    printf ';FFMETADATA1\ntitle=%s\nalbum=%s\nartist=%s\n' "$title" "$title" "$author"
    for ((i = 0; i < chapters; i++)); do
      printf '[CHAPTER]\nTIMEBASE=1/1\nSTART=%d\nEND=%d\ntitle=Chapitre %d\n' $((i * seconds)) $(((i + 1) * seconds)) $((i + 1))
    done
  } > "$dir/metadata.txt"
  ffmpeg -nostdin -loglevel error -y -f lavfi -i "sine=frequency=220:duration=$total" -i "$dir/metadata.txt" \
    -map 0:a -map_metadata 1 -map_chapters 1 -c:a aac -b:a 32k -ac 1 -ar 22050 "$folder/livre.m4b"
}

case "$1" in
  library)
    # a series of two short books, a long one, and enough others to scroll
    book "Alix Aubert/Saga/Vol. 1 - Aube" "Aube" "Alix Aubert" 4 20
    book "Alix Aubert/Saga/Vol. 2 - Zenith" "Zenith" "Alix Aubert" 4 20
    book "Bruno Baran/Longue route" "Longue route" "Bruno Baran" 10 60
    for i in $(seq -w 1 27); do
      book "Carla Canal/Balade $i" "Balade $i" "Carla Canal" 2 15
    done
    rm -f "$dir/metadata.txt"
    ;;

  start)
    docker rm -f lisio-abs > /dev/null 2>&1 || true
    mkdir -p "$dir/config" "$dir/metadata"
    # access tokens of 40 s: they really expire during the tests, instead of after an hour
    docker run -d --name lisio-abs -p "$port:80" -e ACCESS_TOKEN_EXPIRY=40 \
      -v "$dir/config:/config" -v "$dir/metadata:/metadata" -v "$dir/audiobooks:/audiobooks" \
      "ghcr.io/advplyr/audiobookshelf:$2" > /dev/null
    for _ in $(seq 60); do
      if curl -sf "$url/status" > /dev/null; then
        curl -s "$url/status" | jq -r '"Audiobookshelf \(.serverVersion)"'
        exit 0
      fi
      sleep 1
    done
    docker logs --tail 50 lisio-abs
    exit 1
    ;;

  setup)
    curl -sf -X POST "$url/init" -H 'Content-Type: application/json' \
      -d "{\"newRoot\":{\"username\":\"$user\",\"password\":\"$password\"}}"
    echo
    token=$(sign_in | jq -r '.user.accessToken')
    library=$(curl -sf -X POST "$url/api/libraries" -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
      -d '{"name":"Livres","folders":[{"fullPath":"/audiobooks"}],"mediaType":"book","icon":"audiobookshelf","provider":"audible"}' \
      | jq -r '.id')
    curl -sf -X POST "$url/api/libraries/$library/scan" -H "Authorization: Bearer $token" > /dev/null || true
    for _ in $(seq 90); do
      token=$(sign_in | jq -r '.user.accessToken')
      found=$(curl -sf "$url/api/libraries/$library/items?limit=1" -H "Authorization: Bearer $token" | jq -r '.total')
      if [ "$found" = "30" ]; then
        echo "Library ready: $found books"
        exit 0
      fi
      sleep 2
    done
    echo "Only $found books found"
    exit 1
    ;;

  tokens)
    sign_in | jq -r '"OLD_TOKEN=\(.user.token // "")\nOLD_ACCESS_TOKEN=\(.user.accessToken // "")\nOLD_REFRESH_TOKEN=\(.user.refreshToken // "")"'
    ;;
esac

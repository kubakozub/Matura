#!/usr/bin/env bash
# Przygotowanie certyfikatu Apple Distribution (.p12) oraz sekretow GitHub Actions
# na zwyklej maszynie Linux / Google Cloud VM — BEZ MacBooka i bez Keychain Access.
#
# Dwa kroki:
#   1) ./tools/ios-cert-linux.sh csr
#      Tworzy klucz prywatny i plik dist.csr do wgrania na developer.apple.com.
#
#   2) ./tools/ios-cert-linux.sh pack sciezka/do/distribution.cer sciezka/do/AuthKey_XXXX.p8
#      Pakuje pobrany certyfikat w kompatybilny z macOS plik .p12 i (jesli `gh` jest
#      zalogowane) od razu zapisuje sekrety w repozytorium GitHub.
set -euo pipefail

WORK_DIR="${MATURA_CERT_DIR:-$HOME/.matura-apple-certs}"
mkdir -p "$WORK_DIR"
chmod 700 "$WORK_DIR"

TRYB="${1:-help}"

case "$TRYB" in
    csr)
        KEY="$WORK_DIR/dist.key"
        CSR="$WORK_DIR/dist.csr"
        if [ ! -f "$KEY" ]; then
            openssl genrsa -out "$KEY" 2048
            chmod 600 "$KEY"
        fi
        openssl req -new -key "$KEY" -out "$CSR" -subj "/CN=Matura Apple Distribution/C=PL"
        cat <<EOF
Utworzono zadanie certyfikatu:
  CSR : $CSR
  Klucz prywatny (zachowaj!) : $KEY

Teraz w przegladarce:
  1. Wejdz na https://developer.apple.com/account/resources/certificates/add
     -> wybierz "Apple Distribution" -> wgraj plik $CSR -> pobierz "distribution.cer".
  2. Wejdz na https://appstoreconnect.apple.com/access/integrations/api
     -> kliknij "+" (rola: App Manager lub Admin) -> pobierz "AuthKey_XXXXXXXXXX.p8"
     oraz zanotuj Key ID i Issuer ID (oraz 10-znakowe Team ID z developer.apple.com -> Membership).
  3. Uruchom krok 2:
     ./tools/ios-cert-linux.sh pack ~/Pobrane/distribution.cer ~/Pobrane/AuthKey_XXXX.p8
EOF
        ;;

    pack)
        CER="${2:-}"
        P8="${3:-}"
        if [ -z "$CER" ] || [ -z "$P8" ] || [ ! -f "$CER" ] || [ ! -f "$P8" ]; then
            echo "Uzycie: $0 pack <distribution.cer> <AuthKey_XXXX.p8>" >&2
            exit 1
        fi
        KEY="$WORK_DIR/dist.key"
        if [ ! -f "$KEY" ]; then
            echo "Brak klucza $KEY — uruchom najpierw: $0 csr" >&2
            exit 1
        fi
        PEM="$WORK_DIR/distribution.pem"
        P12="$WORK_DIR/dist.p12"
        # Obsluga certyfikatu zarowno w formacie DER (domyslny z Apple), jak i PEM.
        if openssl x509 -inform DER -in "$CER" -out "$PEM" 2>/dev/null; then
            true
        else
            cp "$CER" "$PEM"
        fi

        P12_PASS="$(openssl rand -hex 16)"
        # OpenSSL 3.x wymaga -legacy, aby macOS `security import` odczytal archiwum PKCS#12.
        LEGACY_FLAG=()
        if openssl pkcs12 -help 2>&1 | grep -q -- '-legacy'; then
            LEGACY_FLAG=(-legacy)
        fi
        openssl pkcs12 -export "${LEGACY_FLAG[@]}" \
            -inkey "$KEY" -in "$PEM" -out "$P12" \
            -name "Matura Distribution" -passout "pass:$P12_PASS"

        B64_P12="$(base64 < "$P12" | tr -d '\n\r')"
        B64_P8="$(base64 < "$P8" | tr -d '\n\r')"

        printf 'DIST_CERT_PASSWORD=%s\n' "$P12_PASS" > "$WORK_DIR/sekrety.txt"
        chmod 600 "$WORK_DIR/sekrety.txt"

        if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
            read -r -p "Podaj 10-znakowe APPLE_TEAM_ID (z Membership): " TEAM_ID
            read -r -p "Podaj ASC_KEY_ID (np. 2X9R4HXF34 z nazwy AuthKey_<ID>.p8): " KEY_ID
            read -r -p "Podaj ASC_ISSUER_ID (UUID z App Store Connect -> Integrations): " ISSUER_ID

            printf '%s' "$TEAM_ID"   | gh secret set APPLE_TEAM_ID
            printf '%s' "$KEY_ID"    | gh secret set ASC_KEY_ID
            printf '%s' "$ISSUER_ID" | gh secret set ASC_ISSUER_ID
            printf '%s' "$B64_P8"    | gh secret set ASC_KEY_P8_BASE64
            printf '%s' "$B64_P12"   | gh secret set DIST_CERT_P12_BASE64
            printf '%s' "$P12_PASS"  | gh secret set DIST_CERT_PASSWORD

            echo ""
            echo "Wszystkie 6 sekretow zapisano w GitHub Actions!"
            echo "Mozesz teraz wyslac aplikacje do TestFlight jedna komenda:"
            echo "  gh workflow run ios-appstore.yml --ref kmp-ios"
        else
            cat <<EOF
Plik PKCS#12 gotowy: $P12
Wklej ponizsze sekrety w GitHub -> Settings -> Secrets and variables -> Actions:
  APPLE_TEAM_ID        = (Twoje 10-znakowe Team ID)
  ASC_KEY_ID           = (ID klucza z nazwy AuthKey_<ID>.p8)
  ASC_ISSUER_ID        = (Issuer UUID z App Store Connect)
  DIST_CERT_PASSWORD   = $P12_PASS
  ASC_KEY_P8_BASE64    = $B64_P8
  DIST_CERT_P12_BASE64 = $B64_P12
EOF
        fi
        ;;

    *)
        cat <<EOF
Uzycie:
  $0 csr                                     # Krok 1: wygeneruj dist.csr (bez Maca)
  $0 pack <distribution.cer> <AuthKey.p8>    # Krok 2: spakuj .p12 i wgraj sekrety do GitHuba
EOF
        ;;
esac

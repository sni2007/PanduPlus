import hmac
import hashlib

SECRET_KEY = "KUNCIRAHSIA_PANDUPLUS_EMAIL_MODEL_2026"

def jana_kod_email_telefon(email: str, jenis_telefon: str) -> str:
    clean_email = email.lower().strip()
    clean_device = jenis_telefon.lower().strip()
    payload = f"{clean_email}|{clean_device}"
    signature = hmac.new(
        SECRET_KEY.encode('utf-8'),
        payload.encode('utf-8'),
        hashlib.sha256
    ).hexdigest().upper()
    return f"PND-{signature[:4]}-{signature[4:8]}"

if __name__ == "__main__":
    print("=== PENJANA KOD LESEN PANDU+ PRO ===")
    while True:
        email = input("\nMasukkan E-mel Pembeli (atau 'q' untuk keluar): ")
        if email.lower().strip() == 'q':
            break
        if "@" not in email:
            print("Ralat: Format alamat e-mel tidak sah.")
            continue
        telefon = input("Masukkan Jenis Telefon (cth: Xiaomi 2107113SG): ")
        if not telefon.strip():
            print("Ralat: Jenis telefon tidak boleh kosong.")
            continue
        print(f"--> E-mel   : {email.lower().strip()}")
        print(f"--> Telefon : {telefon.strip()}")
        print(f"--> KOD     : {jana_kod_email_telefon(email, telefon)}")

import hmac
import hashlib

SECRET_SALT = "PANDUPLUS_RAHSIA_2026_JANGAN_DEDAH"

def generate_license_key(email: str, tier: str = "PRO") -> str:
    clean_email = email.strip().lower()
    clean_tier = tier.strip().upper()
    if clean_tier not in ("FREE", "PRO"):
        raise ValueError("Tier mestilah 'FREE' atau 'PRO'")

    payload = f"{clean_email}:{clean_tier}".encode("utf-8")
    digest = hmac.new(SECRET_SALT.encode("utf-8"), payload, hashlib.sha256).hexdigest().upper()

    code = digest[:12]
    formatted = f"{code[0:4]}-{code[4:8]}-{code[8:12]}"
    return f"{clean_tier}-{formatted}"

if __name__ == "__main__":
    pembeli_email = input("Masukkan e-mel pembeli: ")
    jenis_pelan = input("Jenis pelan (FREE / PRO): ")
    kunci = generate_license_key(pembeli_email, jenis_pelan)
    print(f"\nE-mel : {pembeli_email.strip().lower()}")
    print(f"Pelan : {jenis_pelan.strip().upper()}")
    print(f"Kunci : {kunci}")

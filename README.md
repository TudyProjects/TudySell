# TudySell

TudyWorth eşya değerlerine göre sandıktan veya tek komutla tüm envanterden eşya satışı ve SQLite satış geçmişi sunan ekonomi eklentisi.

## Öne Çıkan Özellikler

- 45 slotluk sandık arayüzü: eşyaları koyup kapatınca TudyWorth fiyatlarına göre anında Vault ödemesi
- `/hepsinisat` komutu: üzerindeki zırhlar ve sol el hariç tüm envanteri Paper onay penceresiyle satma
- `/satisgecmisi` ile oyuncunun kendi satış geçmişini 54 slotluk GUI'de incelemesi
- Adminler için `/satisgecmisi <oyuncu>` ile başka oyuncuların satış kayıtlarını inceleme

## Komutlar

| Komut | Türkçe Alias | Açıklama |
| :--- | :--- | :--- |
| `/sell` | `/satis, /sat` | Satılacak eşyaları bırakacağın sandığı açar |
| `/hepsinisat` | `/sellall` | Zırhlar hariç tüm envanteri onay alarak satar |
| `/satisgecmisi [oyuncu]` | `/sellhistory` | Kendi veya (yetkiliysen) başka bir oyuncunun satış geçmişini açar |
| `/tudysell reload` | `—` | Yapılandırma ve mesaj dosyalarını yeniler |

## Yetkiler (Permissions)

| Yetki | Varsayılan | Açıklama |
| :--- | :---: | :--- |
| `tudysell.admin` | `op` | Eklenti yenileme ve başka oyuncunun satış geçmişine bakma yetkisi |

## Kurulum

### Gereksinimler
- Paper 26.4.1+ & Java 25
- Vault (ekonomi işlemleri için)
- TudyWorth (eşya birim değerleri için)

### Adımlar
1. En güncel `TudySell-1.0.jar` dosyasını [Releases](https://github.com/TudyProjects/TudySell/releases/latest) sayfasından indirin.
2. İndirdiğiniz `.jar` dosyasını sunucunuzun `plugins/` klasörüne atın.
3. Sunucuyu başlatın; `plugins/TudySell/` altında yapılandırma ve veri dosyaları otomatik oluşturulur.
4. `config.yml` üzerinden ayarları ve isteğe bağlı `auto-update: true` otomatik güncelleme seçeneğini düzenleyin.

---
**Geliştirici:** `tudy314` · **Seri:** [TudyProjects](https://github.com/TudyProjects)

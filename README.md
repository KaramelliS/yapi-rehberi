<div align="center">
  <img src="src/main/resources/assets/yapirehberi/icon.png" width="80" alt="">
  <h1>Yapı Rehberi</h1>
  <p>Minecraft için Türkçe yapı atölyesi ve yerel MCP sunucusu</p>
  <p><strong>Minecraft Java 26.4.1 · Fabric · Java 25 · Node.js 22+</strong></p>
  <p><a href="https://github.com/KaramelliS/yapi-rehberi/releases/latest"><strong>Son sürümü indir</strong></a> · <a href="#codex">Codex bağlantısı</a> · <a href="docs/kilavuz.md">Oyuncu kılavuzu</a></p>
</div>

> Ladin ve taş kullanarak 9 × 7 tabanlı bir gözetleme kulesi tasarla. Önce malzeme listesini göster, onayladığımda planı oyuna gönder.

Codex planı yerel bir dosyaya kaydeder. Minecraft'ta **B** ile planı aç, **V** ile köşeyi belirle ve **R** ile yapıyı döndür. Rehber sıradaki bloğu gösterir, çantandaki malzemeleri sayar ve hatalı yerleşimleri işaretler.

| Yapı Atölyesi | Dünyadaki hologram |
|:---:|:---:|
| ![Orman çardağının izometrik önizlemesi](docs/workshop-home.png) | ![Hatalı malzeme, hedef ve hatalı yön](docs/feedback-target.png) |
| Önizleme, şablonlar ve ilerleme | Kırmızı yanlış malzeme, altın hedef, turuncu yanlış yön |

*Görüntüler 0.9.0 ve 0.10.3 sürümlerinden.*

## İlk yapını kur

1. Minecraft Java **26.4.1** için [Fabric Loader](https://fabricmc.net/use/installer/) **0.20.1** ve Java **25** kullan.
2. [Yapı Rehberi JAR dosyasını](https://github.com/KaramelliS/yapi-rehberi/releases/download/v0.11.0/yapi-rehberi-0.11.0.jar) ve [Fabric API](https://modrinth.com/mod/fabric-api) **0.170.1+26.4.1** sürümünü aynı profilin `mods` klasörüne koy. Eski kopyaları kaldır.
3. Dünyaya gir ve **B** tuşuna bas. Hazır **Orman çardağı** için 7 × 5 blokluk boş bir alanın kuzeybatı köşesine bakıp **V** tuşuna bas. İlk deneme için MCP gerekmez.

**N** ile mevcut bir yapının iki köşesini seçip şablon oluşturabilirsin. [Villa Mavi](plans/villa.json) ve [Kuzgun Geçidi](plans/kuzgun.json) planlarını denemek için JSON dosyasını Şablonlar ekranına sürükle.

> [!WARNING]
> **K → Hızlı kur** tek oyunculu dünyada blokları değiştirebilir. “Temizle ve kur” seçili hacimdeki dekorları ve plan dışındaki blokları silebilir. Önce dünyanı yedekle ve [geri alma sınırlarını](docs/kilavuz.md#tek-seferde-kurulum) oku.

<a id="codex"></a>
## Codex ile plan üret

[Node.js](https://nodejs.org/) 22 veya üzeri ve Codex CLI kurulu olmalı. [MCP paketini](https://github.com/KaramelliS/yapi-rehberi/releases/download/v0.11.0/yapi-rehberi-mcp-0.11.0.zip) kalıcı bir klasöre çıkar. İçinde `mcp` ve `src` bulunan klasörde terminal aç.

**Linux ve macOS**

```sh
npm --prefix mcp ci
codex mcp add yapi-rehberi -- "$(command -v node)" "$PWD/mcp/server.mjs"
```

**Windows PowerShell**

```powershell
npm.cmd --prefix mcp ci
codex mcp add yapi-rehberi -- (Get-Command node.exe).Source (Resolve-Path .\mcp\server.mjs).Path
```

Yeni bir Codex oturumu aç ve yukarıdaki kule isteğini dene. Plan kaydedildikten sonra oyunda **Esc** ile rehberi kapatıp **B** ile yeniden aç.

### Plan görünmüyorsa

Mod ve MCP varsayılan olarak kullanıcı klasöründeki `.yapi-rehberi/active.json` dosyasını paylaşır. Oyun profilinde `config/yapi-rehberi` klasörü varsa mod ona öncelik verir. Bu durumda `mcp/local.json` oluşturup aynı klasörün tam yolunu yaz.

```json
{"directory": "/tam/yol/profil/config/yapi-rehberi"}
```

MCP sürecinin `YAPI_DIR` değişkeni ayarlıysa bu ayarın önüne geçer. Değişiklikten sonra MCP sunucusunu yeniden başlat.

### MCP araçları

| Araç | İşlev |
| --- | --- |
| `plan_preview` | Kaydetmeden blok sayılarını ve çakışmaları kontrol eder. |
| `plan_publish` | Planı arşivler ve etkin planı değiştirir. |
| `plan_read` | Etkin planı ve malzemeleri okur. |
| `plan_list` | Kayıtlı planları en yeniden başlayarak 20'şer listeler. |
| `plan_restore` | Seçilen arşiv kaydını yeniden etkinleştirir. |

Sunucu standart giriş ve çıkış üzerinden çalışır. Planlar en fazla 112 × 112 blok taban, 224 blok yükseklik, 131.072 blok ve 512 adım içerebilir. Her adım tek katta en fazla altı blok türü kullanır. Önizleme her bloğun oyuncu tarafından erişilebilir olduğunu garanti etmez.

## Kaynaktan derleme

JDK 25 için `JAVA_HOME` ayarla ve depo kökünde çalıştır.

```sh
npm --prefix mcp ci
npm --prefix mcp test
./gradlew clean build
```

Windows'ta `gradlew.bat clean build` kullan. Mod `build/libs` altında oluşur. Gradle, `verifyGuide` ile yönleri, hologramları, malzeme takibini ve geri almayı sınar. [Örnek plan](src/main/resources/demo.json) ve [plan kuralları](AGENTS.md) yeni şablonlar için başlangıç noktasıdır.

Noto Sans yazı tipleri [SIL Open Font License](src/main/resources/LICENSE-NotoSans.txt) kapsamındadır. Bu bağımsız proje Mojang veya Microsoft tarafından desteklenmemektedir.

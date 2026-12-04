# Půjčovna kol – terminálová a webová aplikace

## Datové zdroje

- **MySQL** ukládá ID, jméno, e-mail a roli uživatele, vybavení a rezervace. Tabulka `users` neobsahuje heslo.
- **Textový soubor** ukládá pouze soli a hashe přihlašovacích hesel, přiřazené podle ID uživatele. Umístění souboru určuje `text.credentials.path` v konfiguraci. E-maily zůstávají v MySQL.

Heslo `db.password` v `app.properties` slouží jen k připojení aplikace k MySQL. Přihlašovací heslo uživatele se ověřuje pouze proti textovému souboru. Uživatel bez záznamu v tomto souboru se nepřihlásí, dokud mu nenastavíte heslo pomocí volby `2` nebo `--set-password`.

Po přihlášení služba dostane aktuálního uživatele. Role `ADMIN` vidí všechny rezervace, role `USER` jen vlastní; u běžného uživatele se výběr omezuje už v SQL dotazu.
Administrátor má samostatnou nabídku pro zobrazení všech rezervací a vybavení. Běžný uživatel má nabídku pro košík a vytvoření vlastní rezervace.

Každé SQL DAO dostává stejné JDBC připojení od `SQLConnection`. Připojení se zavře až při ukončení aplikace. Při potvrzení rezervace se ověří vybavení a uloží rezervace i její položky v jedné transakci; při chybě se změny vrátí.

`SQLConnection` sdílí mezi DAO identity mapu podle typu entity a ID. Opakované `getById` a `getAll` v rámci jedné akce používají stejné objekty bez dalších dotazů. Před další akcí v nabídce a na začátku i konci transakce se mapa vyprázdní, aby nové načtení vidělo změny v databázi. Při použití DAO mimo terminálovou nabídku lze mapu vyprázdnit voláním `clearIdentityMap()`.

## Nastavení

1. Spusťte MySQL a připravte databázi `sportrent` se stávajícími tabulkami a uživateli s e-mailem.
2. Pokud chybí `app.properties`, zkopírujte `app.properties.example` na `app.properties`. Doplňte heslo k MySQL a vlastní dlouhý `auth.admin.token`. Konfigurační soubor a soubor s hashi jsou vynechány z verzování.
3. V IntelliJ zvolte JDK 26 a spusťte `org.example.Main` **bez argumentů**. Při prvním spuštění aplikace sama nabídne vytvoření hesla. Správcovský klíč je hodnota `auth.admin.token` v lokálním `app.properties`. Po zadání klíče aplikace vypíše existující e-maily z MySQL; vyberte jeden z nich a nastavte nové heslo.
4. V úvodní nabídce zvolte `1 — Přihlásit se` a přihlaste se e-mailem a heslem. Pro dalšího uživatele nebo změnu hesla zvolte `2 — Nastavit nebo změnit heslo`.

Pokud používáte jinou kopii databáze, ze které je ještě třeba odstranit starý sloupec, spusťte jednorázově `ALTER TABLE users DROP COLUMN password;` až po nastavení textových hesel pro účty, které se mají přihlašovat.

Košík je pouze v paměti aplikace. Odeslání vytvoří rezervaci se stavem `pending`;
administrátor ji může potvrdit a změnit stav na `confirmed`. Skutečná platební brána
není součástí projektu.

## Jednoduché webové rozhraní

S JDK 26 spusťte `org.example.WebMain` z kořene projektu a otevřete
`http://127.0.0.1:8080`. Web používá stejné MySQL, textový soubor hesel a Java služby
jako konzole. Nepotřebuje npm ani žádný webový framework. Port lze změnit pomocí
`-Dweb.port=8081`.


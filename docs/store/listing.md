# Scheda Play Store: testi

> BOZZA da rivedere prima di incollarla in Play Console. Limiti di Play: titolo 30 caratteri,
> descrizione breve 80, descrizione completa 4000. I conteggi sono in fondo.
>
> Nomi di marchi (American Express, PagoFlex, Revolut, Satispay, PayPal, Klarna): i testi non li usano
> di proposito. Le norme di Play sui metadati sconsigliano marchi di terzi senza autorizzazione; descrivere
> la funzione ("carte con rimborso rateale") basta.

---

## Italiano (it-IT)

### Titolo
Gestore Spese: budget e carte

### Descrizione breve
Spese, entrate e carte di credito sul telefono, senza account né pubblicità.

### Descrizione completa
Gestore Spese ti mostra dove vanno i tuoi soldi e quando usciranno davvero dal conto, senza account, senza pubblicità e senza mandare i tuoi dati da nessuna parte.

CONTO E CARTE, OGNUNO AL SUO POSTO
• La dashboard separa il conto corrente dai movimenti del mese: vedi subito saldo, entrate e uscite reali.
• Carte di credito a saldo con ciclo di fatturazione: ogni acquisto entra nel ciclo giusto e sul conto esce un solo addebito, alla data di addebito della carta.
• Estratto della carta: ciclo in corso, prossimo addebito, storico dei cicli già addebitati, plafond usato e disponibile.
• Rimborsi sulla carta che riducono l'addebito, e avviso se una spesa dimenticata cambia un ciclo già addebitato.
• Carte revolving e rateali, piani di rimborso flessibili, pagamenti a rate e "compra ora, paga dopo" con le rate future in vista.
• Conti, carte di debito, contanti e portafogli digitali come metodi di pagamento.

INSERIMENTO VELOCE
• Spese ed entrate in pochi tocchi, con categorie frequenti e suggerimenti per la descrizione.
• Movimenti ricorrenti giornalieri, settimanali, mensili o annuali.
• Scansione dello scontrino: importo, data ed esercente letti dalla foto, direttamente sul telefono.
• Importi in valuta estera convertiti con i cambi ufficiali della Banca Centrale Europea.
• Aggiunta di una spesa anche dall'orologio Wear OS.

REPORT
• Andamento mese per mese e risparmio dell'anno.
• Spesa per categoria, con il dettaglio dei movimenti.
• Esportazione in CSV con le colonne che scegli.

I TUOI DATI RESTANO TUOI
• Tutto è salvato sul telefono: nessun account, nessun server dello sviluppatore.
• Backup completo in un file JSON che salvi dove vuoi, e ripristino in un passaggio.
• Blocco con impronta o volto: con il blocco attivo l'app si richiude dopo un minuto fuori, nasconde l'anteprima nelle app recenti e blocca gli screenshot.
• Importi nascondibili con un tocco quando sei in pubblico.

SU MISURA
• Categorie personalizzate con emoji o immagine.
• Quattro stili grafici, compreso Material You con i colori del tuo sfondo, in chiaro e in scuro.
• In italiano e in inglese.

Gestore Spese è gratuito e senza pubblicità.

---

## English (en-US)

### Title
Expense Manager: card budget

### Short description
Expenses, income and credit cards on your phone: no account, no ads.

### Full description
Expense Manager shows where your money goes and when it actually leaves your account, with no account, no ads and no data sent anywhere.

ACCOUNT AND CARDS, EACH IN ITS PLACE
• The dashboard keeps your current account apart from the month's transactions: balance, real income and outflows at a glance.
• Credit cards with a billing cycle: every purchase lands in the right cycle and your account sees a single charge, on the card's charge date.
• Card statement: current cycle, next charge, history of charged cycles, used and available limit.
• Card refunds that lower the charge, and a warning when a forgotten expense changes a cycle already charged.
• Revolving and installment cards, flexible repayment plans, installment and buy-now-pay-later payments with upcoming installments in view.
• Bank accounts, debit cards, cash and digital wallets as payment methods.

QUICK ENTRY
• Expenses and income in a few taps, with frequent categories and description suggestions.
• Daily, weekly, monthly or yearly recurring transactions.
• Receipt scanning: amount, date and merchant read from the photo, right on your phone.
• Foreign currency amounts converted with official European Central Bank rates.
• Add an expense from your Wear OS watch too.

REPORTS
• Month by month trend and yearly savings.
• Spending by category, with the transaction details.
• CSV export with the columns you choose.

YOUR DATA STAYS YOURS
• Everything is stored on your phone: no account, no developer servers.
• Full backup to a JSON file you save wherever you like, and one-step restore.
• Fingerprint or face lock: with the lock on, the app locks again after a minute away, hides its preview in recent apps and blocks screenshots.
• Hide amounts with one tap when you are in public.

MADE TO FIT
• Custom categories with emoji or image.
• Four visual styles, including Material You with your wallpaper colors, in light and dark.
• In English and Italian.

Expense Manager is free and has no ads.

---

## Altri campi della scheda
- **Categoria**: Finanza. **Tag**: gestione spese, budget, carte di credito.
- **Email di contatto**: quella della privacy policy. **Sito web**: facoltativo (es. il repository GitHub).
- **Privacy policy**: l'indirizzo dove pubblichi docs/store/privacy-policy.md.
- **Classificazione dei contenuti**: nessun contenuto sensibile; l'app non gestisce pagamenti reali né denaro.
- **Annunci**: l'app non contiene annunci.

## Conteggio caratteri
- IT Titolo: 29/30
- IT Descrizione breve: 76/80
- IT Descrizione completa: 2146/4000
- EN Title: 28/30
- EN Short description: 68/80
- EN Full description: 1976/4000

## Immagini della scheda
- **Icona** 512x512: `docs/store/icon/play-store-icon-512.png` (sorgente `icon.svg`).
- **Immagine in evidenza** 1024x500: `docs/store/feature/feature_it.png`, `feature_en.png` (sorgenti `.svg`).
- **Screenshot telefono** 1344x2688 (2:1, il massimo che Play accetta), in `docs/store/screenshots/it/` e `en/`:
  1 dashboard, 2 estratto carta, 3 inserimento, 4 report.
- I dati negli screenshot sono inventati: `docs/store/screenshots/make_demo_backup.py` genera i backup
  `demo_it.json` / `demo_en.json`. Per rifarli: ripristinare il backup nell'app (Impostazioni > Gestione dati),
  riavviarla (le categorie predefinite si creano nella lingua dell'app), scattare con
  `adb exec-out screencap -p` e ritagliare al centro a 1344x2688 con `sips -c 2688 1344`.

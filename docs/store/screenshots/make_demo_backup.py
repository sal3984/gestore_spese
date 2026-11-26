"""Genera i backup JSON (v2) con dati demo per gli screenshot dello store: demo_it.json e demo_en.json.

Dati inventati, coerenti con la logica dell'app al 26/11/2026: carta a saldo che chiude il 20 e addebita il
15, ciclo di ottobre gia' addebitato sul conto, ciclo di novembre chiuso, ciclo di dicembre in corso.
Le categorie non sono nel backup: l'app crea quelle predefinite nella lingua del telefono.
Uso: python3 make_demo_backup.py <cartella di uscita>
"""
import json
import sys

TEXT = {
    "it": {
        "conto": "Conto corrente", "visa": "Visa", "contanti": "Contanti",
        "salary": "Stipendio", "rent": "Affitto", "power": "Bolletta luce", "internet": "Internet casa",
        "gym": "Palestra", "groceries": "Supermercato", "fuel": "Benzina", "dinner": "Cena con amici",
        "shoes": "Scarpe da corsa", "books": "Libri", "pizza": "Pizzeria", "refund": "Reso scarpe",
        "cinema": "Cinema", "weekly": "Spesa settimanale", "coffee": "Caffè e cornetto", "market": "Mercato",
        "pharmacy": "Farmacia", "charge": "Addebito Visa",
    },
    "en": {
        "conto": "Current account", "visa": "Visa", "contanti": "Cash",
        "salary": "Salary", "rent": "Rent", "power": "Electricity bill", "internet": "Home internet",
        "gym": "Gym", "groceries": "Groceries", "fuel": "Fuel", "dinner": "Dinner with friends",
        "shoes": "Running shoes", "books": "Books", "pizza": "Pizza place", "refund": "Shoes returned",
        "cinema": "Cinema", "weekly": "Weekly shopping", "coffee": "Coffee and croissant", "market": "Market",
        "pharmacy": "Pharmacy", "charge": "Charge Visa",
    },
}

# cycle month -> (closing date, due date, status)
CYCLES = {
    "2026-10": ("2026-10-20", "2026-11-15", "PAID"),
    "2026-11": ("2026-11-20", "2026-12-15", "CLOSED"),
    "2026-12": ("2026-12-20", "2027-01-15", "OPEN"),
}


def tx(id_, date, key, amount, category, method, kind="expense", cycle=None, t=None, **extra):
    card = method == "visa"
    row = {
        "id": id_, "date": date, "description": t[key], "amount": amount, "categoryId": category,
        "type": kind, "isCreditCard": card,
        "effectiveDate": CYCLES[cycle][1] if cycle else date,
        "originalAmount": amount, "originalCurrency": "EUR", "paymentMethodId": method,
        "recurrenceType": "none",
    }
    if cycle:
        row["billingCycleId"] = f"visa:{cycle}"
    row.update(extra)
    return row


def backup(lang):
    t = TEXT[lang]
    rows = []
    for month in ("09", "10", "11"):
        rows += [
            tx(f"salary-{month}", f"2026-{month}-01", "salary", 1850.0, "salary", "conto", "income", t=t),
            tx(f"rent-{month}", f"2026-{month}-03", "rent", 650.0, "housing", "conto", t=t),
            tx(f"gym-{month}", f"2026-{month}-05", "gym", 39.9, "entertainment", "conto", t=t),
        ]
    rows += [
        tx("power-09", "2026-09-10", "power", 68.5, "bills", "conto", t=t),
        tx("power-10", "2026-10-10", "power", 71.3, "bills", "conto", t=t),
        tx("internet-10", "2026-10-12", "internet", 29.9, "bills", "conto", t=t),
        tx("power-11", "2026-11-10", "power", 74.2, "bills", "conto", t=t),
        tx("internet-11", "2026-11-12", "internet", 29.9, "bills", "conto", t=t),
        # Ciclo di ottobre (21/09-20/10), addebitato il 15/11
        tx("v-0924", "2026-09-24", "groceries", 92.1, "food", "visa", cycle="2026-10", t=t),
        tx("v-1002", "2026-10-02", "fuel", 55.0, "transport", "visa", cycle="2026-10", t=t),
        tx("v-1009", "2026-10-09", "dinner", 48.5, "food", "visa", cycle="2026-10", t=t),
        tx("v-1016", "2026-10-16", "shoes", 89.9, "shopping", "visa", cycle="2026-10", t=t),
        # Ciclo di novembre (21/10-20/11), chiuso, addebito il 15/12
        tx("v-1025", "2026-10-25", "groceries", 78.4, "food", "visa", cycle="2026-11", t=t),
        tx("v-1105", "2026-11-05", "fuel", 60.0, "transport", "visa", cycle="2026-11", t=t),
        tx("v-1108", "2026-11-08", "books", 32.5, "shopping", "visa", cycle="2026-11", t=t),
        tx("v-1112", "2026-11-12", "refund", 25.0, "refund", "visa", "income", cycle="2026-11", t=t),
        tx("v-1114", "2026-11-14", "pizza", 42.0, "food", "visa", cycle="2026-11", t=t),
        # Ciclo di dicembre (21/11-20/12), in corso
        tx("v-1122", "2026-11-22", "cinema", 18.0, "entertainment", "visa", cycle="2026-12", t=t),
        tx("v-1124", "2026-11-24", "weekly", 64.3, "food", "visa", cycle="2026-12", t=t),
        tx("c-1119", "2026-11-19", "coffee", 3.8, "food", "contanti", t=t),
        tx("c-1123", "2026-11-23", "market", 12.5, "food", "contanti", t=t),
        tx("pharmacy-11", "2026-11-24", "pharmacy", 23.5, "health", "conto", t=t),
    ]
    october_total = round(sum(r["amount"] for r in rows if r.get("billingCycleId") == "visa:2026-10"), 2)
    rows.append(
        tx("settle-2026-10", "2026-11-15", "charge", october_total, "credit_card_payment", "conto", t=t,
           sourceRef="cycle:visa:2026-10:settlement"),
    )
    cycles = [
        {
            "id": f"visa:{month}", "paymentMethodId": "visa", "cycleMonth": month, "closingDate": closing,
            "dueDate": due, "status": status, "paymentMode": "SALDO",
            **({"settlementTransactionId": "settle-2026-10"} if month == "2026-10" else {}),
        }
        for month, (closing, due, status) in CYCLES.items()
    ]
    return {
        "version": 2,
        "transactions": rows,
        "categories": [],
        "creditCard": [],
        "paymentMethods": [
            {"id": "conto", "name": t["conto"], "provider": "DEBIT_CARD", "isActive": True},
            {"id": "visa", "name": t["visa"], "provider": "CREDIT_CARD_SALDO", "isActive": True},
            {"id": "contanti", "name": t["contanti"], "provider": "CASH", "isActive": True},
        ],
        "creditCardDetails": [
            {"paymentMethodId": "visa", "cardType": "SALDO", "limit": 2500.0, "closingDay": 20, "paymentDay": 15,
             "linkedPaymentMethodId": "conto"},
        ],
        "billingCycles": cycles,
    }


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    for lang in TEXT:
        with open(f"{out}/demo_{lang}.json", "w", encoding="utf-8") as f:
            json.dump(backup(lang), f, ensure_ascii=False, indent=1)

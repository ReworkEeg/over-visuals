"""Регистрация аккаунта Over Visuals из GitHub Issue.

Читает тело заявки из переменной ISSUE_BODY, проверяет логин, соль и хэш,
выдаёт UID (свой, если свободен, иначе следующий) и дописывает docs/accounts.json.
Результат (текст ответа в заявку) пишется в файл из RESULT_FILE, код выхода 0 - добавлен, 1 - отказ.
"""
import datetime
import json
import os
import re
import sys

ACCOUNTS = os.environ.get("ACCOUNTS_FILE", "docs/accounts.json")


def fail(text):
    with open(os.environ.get("RESULT_FILE", "result.md"), "w", encoding="utf-8") as f:
        f.write("❌ " + text + "\n\nИсправьте и создайте новую заявку на сайте.")
    sys.exit(1)


def main():
    body = os.environ.get("ISSUE_BODY", "")
    m = re.search(r"```json\s*(\{.*?\})\s*```", body, re.S)
    if not m:
        fail("В заявке нет данных аккаунта.")
    try:
        req = json.loads(m.group(1))
    except ValueError:
        fail("Данные заявки повреждены.")
    login = str(req.get("login", ""))
    salt = str(req.get("salt", ""))
    pw_hash = str(req.get("hash", ""))
    iters = req.get("iter")
    want = req.get("uid")
    if not re.fullmatch(r"[A-Za-z0-9_]{3,16}", login):
        fail("Логин: латиница, цифры и _, 3-16 символов.")
    if not re.fullmatch(r"[0-9a-f]{32}", salt) or not re.fullmatch(r"[0-9a-f]{64}", pw_hash):
        fail("Неверный формат соли или хэша.")
    if not isinstance(iters, int) or not 100000 <= iters <= 1000000:
        fail("Неверное число итераций.")
    if want is not None and (not isinstance(want, int) or not 1 <= want <= 999999):
        fail("UID должен быть числом от 1 до 999999.")

    with open(ACCOUNTS, encoding="utf-8") as f:
        data = json.load(f)
    users = data.setdefault("users", [])
    if any(u["login"].lower() == login.lower() for u in users):
        fail("Логин " + login + " уже занят.")
    taken = {u["uid"] for u in users}
    note = ""
    if want is not None and want not in taken:
        uid = want
    else:
        if want is not None:
            note = " (UID " + str(want) + " уже был занят)"
        uid = max(taken | {0}) + 1
        while uid in taken:
            uid += 1
    users.append({
        "uid": uid,
        "login": login,
        "salt": salt,
        "hash": pw_hash,
        "iter": iters,
        "created": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    })
    users.sort(key=lambda u: u["uid"])
    with open(ACCOUNTS, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    with open(os.environ.get("RESULT_FILE", "result.md"), "w", encoding="utf-8") as f:
        f.write("✅ Аккаунт **" + login + "** создан. Ваш UID: **" + str(uid) + "**" + note +
                ".\n\nЧерез 1-2 минуты (пока обновится сайт) можно входить на сайте и в лаунчере.")


if __name__ == "__main__":
    main()

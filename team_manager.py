import json
import os
import sys
from datetime import datetime

TEAM_DIR = ".antigravity/team"


def init_team():
    """Inicializa la infraestructura del equipo Locobot."""
    os.makedirs(f"{TEAM_DIR}/mailbox", exist_ok=True)
    os.makedirs(f"{TEAM_DIR}/locks", exist_ok=True)
    tasks_path = f"{TEAM_DIR}/tasks.json"
    if not os.path.exists(tasks_path):
        with open(tasks_path, 'w', encoding='utf-8') as f:
            json.dump({"tasks": [], "members": []}, f, indent=2, ensure_ascii=False)
    if not os.path.exists(f"{TEAM_DIR}/broadcast.msg"):
        with open(f"{TEAM_DIR}/broadcast.msg", 'w', encoding='utf-8') as f:
            f.write("")
    print("✓ Infraestructura 'Equipo Locobot' lista.")
    print(f"  → {TEAM_DIR}/tasks.json")
    print(f"  → {TEAM_DIR}/mailbox/")
    print(f"  → {TEAM_DIR}/locks/")
    print(f"  → {TEAM_DIR}/broadcast.msg")


def assign_task(title, assigned_to, deps=[]):
    """Asigna una nueva tarea con soporte para dependencias."""
    path = f"{TEAM_DIR}/tasks.json"
    with open(path, 'r+', encoding='utf-8') as f:
        data = json.load(f)
        task = {
            "id": len(data["tasks"]) + 1,
            "title": title,
            "status": "PENDING",
            "plan_approved": False,
            "assigned_to": assigned_to,
            "dependencies": deps,
            "created_at": datetime.now().isoformat()
        }
        data["tasks"].append(task)
        f.seek(0)
        f.truncate()
        json.dump(data, f, indent=2, ensure_ascii=False)
    print(f"✓ Tarea #{task['id']} '{title}' asignada a [{assigned_to}].")


def update_task_status(task_id, new_status):
    """Actualiza el estado de una tarea (PENDING, IN_PROGRESS, COMPLETED, BLOCKED)."""
    path = f"{TEAM_DIR}/tasks.json"
    with open(path, 'r+', encoding='utf-8') as f:
        data = json.load(f)
        found = False
        for task in data["tasks"]:
            if task["id"] == int(task_id):
                old_status = task["status"]
                task["status"] = new_status
                task["updated_at"] = datetime.now().isoformat()
                found = True
                print(f"✓ Tarea #{task_id}: {old_status} → {new_status}")
                break
        if not found:
            print(f"✗ Tarea #{task_id} no encontrada.")
            return
        f.seek(0)
        f.truncate()
        json.dump(data, f, indent=2, ensure_ascii=False)


def approve_plan(task_id):
    """Marca el plan de una tarea como aprobado por Locobot."""
    path = f"{TEAM_DIR}/tasks.json"
    with open(path, 'r+', encoding='utf-8') as f:
        data = json.load(f)
        for task in data["tasks"]:
            if task["id"] == int(task_id):
                task["plan_approved"] = True
                task["approved_at"] = datetime.now().isoformat()
                print(f"✓ Plan de tarea #{task_id} APROBADO por Locobot.")
                break
        f.seek(0)
        f.truncate()
        json.dump(data, f, indent=2, ensure_ascii=False)


def broadcast(sender, text):
    """Envía un mensaje a todos los miembros del equipo."""
    msg = {
        "de": sender,
        "tipo": "BROADCAST",
        "mensaje": text,
        "timestamp": datetime.now().isoformat()
    }
    with open(f"{TEAM_DIR}/broadcast.msg", 'a', encoding='utf-8') as f:
        f.write(json.dumps(msg, ensure_ascii=False) + "\n")
    print(f"✓ Broadcast enviado por [{sender}]: {text[:60]}...")


def send_message(sender, receiver, text):
    """Envía un mensaje directo al buzón de un agente específico."""
    msg = {
        "de": sender,
        "para": receiver,
        "mensaje": text,
        "timestamp": datetime.now().isoformat()
    }
    mailbox_path = f"{TEAM_DIR}/mailbox/{receiver}.msg"
    with open(mailbox_path, 'a', encoding='utf-8') as f:
        f.write(json.dumps(msg, ensure_ascii=False) + "\n")
    print(f"✓ Mensaje enviado de [{sender}] a [{receiver}].")


def read_mailbox(agent):
    """Lee todos los mensajes del buzón de un agente."""
    mailbox_path = f"{TEAM_DIR}/mailbox/{agent}.msg"
    if not os.path.exists(mailbox_path):
        print(f"📭 Buzón de [{agent}] vacío.")
        return
    with open(mailbox_path, 'r', encoding='utf-8') as f:
        lines = f.readlines()
    print(f"📬 Buzón de [{agent}] — {len(lines)} mensaje(s):")
    for line in lines:
        msg = json.loads(line.strip())
        print(f"  [De: {msg['de']}] {msg['mensaje']}")


def acquire_lock(filename):
    """Adquiere un semáforo para editar un archivo de forma segura."""
    lock_path = f"{TEAM_DIR}/locks/{filename}.lock"
    if os.path.exists(lock_path):
        with open(lock_path, 'r', encoding='utf-8') as f:
            owner = f.read()
        print(f"✗ LOCK activo en '{filename}'. Propietario: {owner}")
        return False
    with open(lock_path, 'w', encoding='utf-8') as f:
        f.write(datetime.now().isoformat())
    print(f"🔒 Lock adquirido: {filename}")
    return True


def release_lock(filename):
    """Libera un semáforo de archivo."""
    lock_path = f"{TEAM_DIR}/locks/{filename}.lock"
    if os.path.exists(lock_path):
        os.remove(lock_path)
        print(f"🔓 Lock liberado: {filename}")
    else:
        print(f"⚠ No existe lock para '{filename}'.")


def list_tasks():
    """Muestra el tablero de tareas del equipo."""
    path = f"{TEAM_DIR}/tasks.json"
    if not os.path.exists(path):
        print("✗ No se ha inicializado el equipo. Ejecuta: python team_manager.py init")
        return
    with open(path, 'r', encoding='utf-8') as f:
        data = json.load(f)
    tasks = data.get("tasks", [])
    if not tasks:
        print("📋 Sin tareas registradas.")
        return
    print(f"\n{'#':>3}  {'ESTADO':<12} {'APROBADO':<10} {'ASIGNADO A':<20} {'TÍTULO'}")
    print("-" * 70)
    status_icons = {
        "PENDING": "⏳",
        "IN_PROGRESS": "🔄",
        "COMPLETED": "✅",
        "BLOCKED": "🚫"
    }
    for t in tasks:
        icon = status_icons.get(t['status'], '?')
        approved = "✓" if t.get("plan_approved") else "✗"
        deps = f" [deps: {t['dependencies']}]" if t.get("dependencies") else ""
        print(f"{t['id']:>3}  {icon} {t['status']:<10} {approved:<10} {t['assigned_to']:<20} {t['title']}{deps}")
    print()


def print_help():
    print("""
╔══════════════════════════════════════════════╗
║        Equipo Locobot — Team Manager         ║
╚══════════════════════════════════════════════╝

Uso: python team_manager.py <comando> [args...]

Comandos disponibles:
  init                              Inicializa la infraestructura del equipo
  assign <título> <agente> [deps]   Asigna una nueva tarea (deps: "1,2,3")
  status <id_tarea> <nuevo_estado>  Actualiza estado de una tarea
  approve <id_tarea>                Aprueba el plan de una tarea (Locobot)
  broadcast <emisor> <mensaje>      Envía mensaje a todo el equipo
  msg <emisor> <receptor> <texto>   Envía mensaje directo
  read <agente>                     Lee el buzón de un agente
  lock <archivo>                    Adquiere semáforo de archivo
  unlock <archivo>                  Libera semáforo de archivo
  tasks                             Muestra tablero de tareas
  help                              Muestra esta ayuda
""")


if __name__ == "__main__":
    if len(sys.argv) < 2 or sys.argv[1] == "help":
        print_help()
    elif sys.argv[1] == "init":
        init_team()
    elif sys.argv[1] == "assign" and len(sys.argv) >= 4:
        deps = [int(x) for x in sys.argv[4].split(",")] if len(sys.argv) > 4 else []
        assign_task(sys.argv[2], sys.argv[3], deps)
    elif sys.argv[1] == "status" and len(sys.argv) == 4:
        update_task_status(sys.argv[2], sys.argv[3])
    elif sys.argv[1] == "approve" and len(sys.argv) == 3:
        approve_plan(sys.argv[2])
    elif sys.argv[1] == "broadcast" and len(sys.argv) >= 4:
        broadcast(sys.argv[2], " ".join(sys.argv[3:]))
    elif sys.argv[1] == "msg" and len(sys.argv) >= 5:
        send_message(sys.argv[2], sys.argv[3], " ".join(sys.argv[4:]))
    elif sys.argv[1] == "read" and len(sys.argv) == 3:
        read_mailbox(sys.argv[2])
    elif sys.argv[1] == "lock" and len(sys.argv) == 3:
        acquire_lock(sys.argv[2])
    elif sys.argv[1] == "unlock" and len(sys.argv) == 3:
        release_lock(sys.argv[2])
    elif sys.argv[1] == "tasks":
        list_tasks()
    else:
        print("✗ Comando no reconocido. Usa: python team_manager.py help")

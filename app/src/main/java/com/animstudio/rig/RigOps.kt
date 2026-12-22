package com.animstudio.rig

import androidx.compose.ui.geometry.Offset
import com.animstudio.engine.DrawingState
import com.animstudio.engine.Tool
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

private fun angleOf(v: Offset): Float =
    Math.toDegrees(atan2(v.y.toDouble(), v.x.toDouble())).toFloat()

fun DrawingState.newBoneId(): Int = (bones.maxOfOrNull { it.id } ?: 0) + 1

fun DrawingState.newChainId(): Int = (ikChains.maxOfOrNull { it.id } ?: 0) + 1

// ---------------- Criação e hierarquia ----------------

fun DrawingState.createBone(headW: Offset, tailW: Offset, parentId: Int, name: String? = null): Int {
    val rest = boneWorlds(false)
    val id = newBoneId()
    val pw = rest[parentId]
    val v = tailW - headW
    val worldAngle = angleOf(v)
    val len = max(v.getDistance(), 5f)
    val bone = if (pw != null) {
        val local = Skeleton.rot(headW - Offset(pw.x, pw.y), -pw.angle)
        Bone(
            id = id, name = name ?: "Osso $id", parentId = parentId,
            restX = local.x, restY = local.y,
            restAngle = Skeleton.normAngle(worldAngle - pw.angle), length = len
        )
    } else {
        Bone(
            id = id, name = name ?: "Osso $id", parentId = NO_BONE,
            restX = headW.x, restY = headW.y, restAngle = worldAngle, length = len
        )
    }
    beginEdit()
    bones.add(bone)
    revision += 1
    selectedBone = id
    return id
}

fun DrawingState.addChildBone(parentId: Int): Int {
    val w = boneWorlds(false)[parentId] ?: return -1
    val parent = bones.firstOrNull { it.id == parentId } ?: return -1
    val len = max(parent.length * 0.7f, 20f)
    val dir = Skeleton.rot(Offset(1f, 0f), w.angle)
    val head = Offset(w.tx, w.ty)
    return createBone(head, head + dir * len, parentId)
}

fun DrawingState.addParentBone(childId: Int): Int {
    val child = bones.firstOrNull { it.id == childId } ?: return -1
    val rest = boneWorlds(false)
    val cw = rest[childId] ?: return -1
    val oldParent = child.parentId
    val len = max(child.length * 0.8f, 20f)
    val dir = Skeleton.rot(Offset(1f, 0f), cw.angle)
    val tail = Offset(cw.x, cw.y)
    val head = tail - dir * len
    val newId = newBoneId()
    val pw = rest[oldParent]
    val newBone = if (pw != null) {
        val local = Skeleton.rot(head - Offset(pw.x, pw.y), -pw.angle)
        Bone(
            id = newId, name = "Osso $newId", parentId = oldParent,
            restX = local.x, restY = local.y,
            restAngle = Skeleton.normAngle(cw.angle - pw.angle), length = len
        )
    } else {
        Bone(
            id = newId, name = "Osso $newId", parentId = NO_BONE,
            restX = head.x, restY = head.y, restAngle = cw.angle, length = len
        )
    }
    beginEdit()
    bones.add(newBone)
    val i = bones.indexOfFirst { it.id == childId }
    if (i >= 0) {
        bones[i] = bones[i].copy(parentId = newId, restX = len, restY = 0f, restAngle = 0f)
    }
    revision += 1
    selectedBone = newId
    return newId
}

/** O osso candidate é descendente de ancestor? */
fun DrawingState.isDescendant(candidateId: Int, ancestorId: Int): Boolean {
    val byId = HashMap<Int, Bone>()
    for (b in bones) byId[b.id] = b
    var curId = candidateId
    var guard = 0
    while (guard < 2000) {
        val b = byId[curId] ?: return false
        if (b.parentId == ancestorId) return true
        if (b.parentId == NO_BONE) return false
        curId = b.parentId
        guard++
    }
    return false
}

/** Muda o pai mantendo a posição de repouso no palco. */
fun DrawingState.reparentBone(id: Int, newParentId: Int): Boolean {
    val i = bones.indexOfFirst { it.id == id }
    if (i < 0 || newParentId == id) return false
    if (newParentId != NO_BONE && isDescendant(newParentId, id)) return false
    val rest = boneWorlds(false)
    val bw = rest[id] ?: return false
    val pw = if (newParentId == NO_BONE) null else rest[newParentId]
    if (newParentId != NO_BONE && pw == null) return false
    beginEdit()
    bones[i] = if (pw != null) {
        val local = Skeleton.rot(Offset(bw.x - pw.x, bw.y - pw.y), -pw.angle)
        bones[i].copy(
            parentId = newParentId, restX = local.x, restY = local.y,
            restAngle = Skeleton.normAngle(bw.angle - pw.angle)
        )
    } else {
        bones[i].copy(parentId = NO_BONE, restX = bw.x, restY = bw.y, restAngle = bw.angle)
    }
    revision += 1
    return true
}

fun DrawingState.deleteBone(id: Int) {
    val b = bones.firstOrNull { it.id == id } ?: return
    val rest = boneWorlds(false)
    val pw = rest[b.parentId]
    beginEdit()
    for (i in bones.indices) {
        val c = bones[i]
        if (c.parentId != id) continue
        val cw = rest[c.id] ?: continue
        bones[i] = if (pw != null) {
            val local = Skeleton.rot(Offset(cw.x - pw.x, cw.y - pw.y), -pw.angle)
            c.copy(
                parentId = b.parentId, restX = local.x, restY = local.y,
                restAngle = Skeleton.normAngle(cw.angle - pw.angle)
            )
        } else {
            c.copy(parentId = NO_BONE, restX = cw.x, restY = cw.y, restAngle = cw.angle)
        }
    }
    bones.removeAll { it.id == id }
    for (i in bones.indices) {
        val c = bones[i]
        if (c.aimTargetId == id || c.driverId == id) {
            bones[i] = c.copy(
                aimTargetId = if (c.aimTargetId == id) NO_BONE else c.aimTargetId,
                driverId = if (c.driverId == id) NO_BONE else c.driverId
            )
        }
    }
    ikChains.removeAll { it.tipId == id || it.targetBoneId == id }
    for (i in layers.indices) {
        val ly = layers[i]
        val lm = ly.mesh
        if (ly.boundBoneId == id || lm != null || PointOps.hasWeights(ly)) {
            layers[i] = ly.copy(
                boundBoneId = if (ly.boundBoneId == id) NO_BONE else ly.boundBoneId,
                mesh = if (lm != null) MeshOps.removeBone(lm, id) else null,
                elements = PointOps.removeBone(ly.elements, id)
            )
        }
    }
    if (selectedBone == id) selectedBone = NO_BONE
    animation = animation.without(true, id)
    revision += 1
}

/** Duplica o osso com todos os descendentes. */
fun DrawingState.duplicateBone(id: Int): Int {
    if (bones.none { it.id == id }) return -1
    val subtree = ArrayList<Bone>()
    val queue = ArrayList<Int>()
    queue.add(id)
    var qi = 0
    while (qi < queue.size) {
        val cur = queue[qi]
        qi++
        val b = bones.firstOrNull { it.id == cur } ?: continue
        subtree.add(b)
        for (c in bones) {
            if (c.parentId == cur) queue.add(c.id)
        }
    }
    beginEdit()
    var next = newBoneId()
    val map = HashMap<Int, Int>()
    for (b in subtree) {
        map[b.id] = next
        next++
    }
    for (b in subtree) {
        val nid = map[b.id] ?: continue
        val isRoot = b.id == id
        bones.add(
            b.copy(
                id = nid,
                name = if (isRoot) b.name + " cópia" else b.name,
                parentId = if (isRoot) b.parentId else (map[b.parentId] ?: b.parentId),
                restX = if (isRoot) b.restX + 30f else b.restX,
                restY = if (isRoot) b.restY + 30f else b.restY,
                aimTargetId = map[b.aimTargetId] ?: b.aimTargetId,
                driverId = map[b.driverId] ?: b.driverId
            )
        )
    }
    revision += 1
    selectedBone = map[id] ?: NO_BONE
    return selectedBone
}

// ---------------- Edição do repouso ----------------

fun DrawingState.moveBoneRestHead(id: Int, headW: Offset) {
    val i = bones.indexOfFirst { it.id == id }
    if (i < 0) return
    val b = bones[i]
    if (b.locked) return
    val pw = boneWorlds(false)[b.parentId]
    val local = if (pw != null) Skeleton.rot(headW - Offset(pw.x, pw.y), -pw.angle) else headW
    bones[i] = b.copy(restX = local.x, restY = local.y)
    revision += 1
}

fun DrawingState.moveBoneRestTail(id: Int, tailW: Offset) {
    val i = bones.indexOfFirst { it.id == id }
    if (i < 0) return
    val b = bones[i]
    if (b.locked) return
    val rest = boneWorlds(false)
    val bw = rest[id] ?: return
    val v = tailW - Offset(bw.x, bw.y)
    val len = max(v.getDistance(), 5f)
    val parentAngle = rest[b.parentId]?.angle ?: 0f
    bones[i] = b.copy(restAngle = Skeleton.normAngle(angleOf(v) - parentAngle), length = len)
    // filhos ligados à ponta acompanham o novo comprimento
    for (j in bones.indices) {
        val c = bones[j]
        if (c.parentId == id && abs(c.restX - b.length) < 1.5f && abs(c.restY) < 1.5f) {
            bones[j] = c.copy(restX = len)
        }
    }
    revision += 1
}

// ---------------- Pose (FK) ----------------

fun DrawingState.poseRotateBone(id: Int, pointW: Offset) {
    val i = bones.indexOfFirst { it.id == id }
    if (i < 0) return
    val b = bones[i]
    if (b.locked) return
    val worlds = boneWorlds(true)
    val bw = worlds[id] ?: return
    val v = pointW - Offset(bw.x, bw.y)
    if (v.getDistance() < 1f) return
    val parentAngle = worlds[b.parentId]?.angle ?: 0f
    var pose = Skeleton.normAngle(angleOf(v) - parentAngle - b.restAngle)
    if (b.limitRot) pose = pose.coerceIn(min(b.minRot, b.maxRot), max(b.minRot, b.maxRot))
    writePose(i, b.copy(poseAngle = pose), listOf(Channel.ANGLE))
}

fun DrawingState.poseTranslateBone(id: Int, headW: Offset) {
    val i = bones.indexOfFirst { it.id == id }
    if (i < 0) return
    val b = bones[i]
    if (b.locked) return
    val pw = boneWorlds(true)[b.parentId]
    val local = if (pw != null && pw.scale > 0.0001f) {
        Skeleton.rot(headW - Offset(pw.x, pw.y), -pw.angle) / pw.scale
    } else {
        headW
    }
    var x = local.x - b.restX
    var y = local.y - b.restY
    if (b.limitPos) {
        val len = Offset(x, y).getDistance()
        if (len > b.maxPos && len > 0f) {
            x *= b.maxPos / len
            y *= b.maxPos / len
        }
    }
    writePose(i, b.copy(poseX = x, poseY = y), listOf(Channel.X, Channel.Y))
}

fun DrawingState.resetPose() {
    beginEdit()
    for (i in bones.indices) {
        bones[i] = bones[i].copy(poseX = 0f, poseY = 0f, poseAngle = 0f, poseScale = 1f)
    }
    revision += 1
}

// ---------------- IK, pin, alvo, comandado ----------------

/** Cria IK com um osso de controlo como alvo. Devolve null se correu bem, ou a mensagem de erro. */
fun DrawingState.addIk(tipId: Int, length: Int): String? {
    if (bones.none { it.id == tipId }) return "Seleciona um osso."
    if (ikChains.any { it.tipId == tipId }) return "Este osso já tem IK ou pin."
    val chain = Skeleton.chainOf(bones, tipId, length)
    if (chain.size < 2) return "A cadeia precisa de pelo menos 2 ossos: o osso e o pai."
    val rest = boneWorlds(false)
    if (!Skeleton.isConnected(chain, rest)) {
        return "Os ossos não estão ligados: cada osso tem de começar na ponta do pai."
    }
    val tw = rest[tipId] ?: return "Osso inválido."
    beginEdit()
    val targetId = newBoneId()
    bones.add(
        Bone(
            id = targetId, name = "Alvo IK $targetId", parentId = NO_BONE,
            restX = tw.tx, restY = tw.ty, restAngle = 0f, length = 30f, control = true
        )
    )
    ikChains.add(IkChain(id = newChainId(), tipId = tipId, length = chain.size, targetBoneId = targetId))
    revision += 1
    selectedBone = targetId
    return null
}

/** Prende a ponta do osso ao ponto onde está agora. */
fun DrawingState.addPin(tipId: Int, length: Int): String? {
    if (bones.none { it.id == tipId }) return "Seleciona um osso."
    if (ikChains.any { it.tipId == tipId }) return "Este osso já tem IK ou pin."
    val chain = Skeleton.chainOf(bones, tipId, length)
    if (chain.size < 2) return "O pin precisa de pelo menos 2 ossos: o osso e o pai."
    if (!Skeleton.isConnected(chain, boneWorlds(false))) {
        return "Os ossos não estão ligados: cada osso tem de começar na ponta do pai."
    }
    val tw = boneWorlds(true)[tipId] ?: return "Osso inválido."
    beginEdit()
    ikChains.add(
        IkChain(
            id = newChainId(), tipId = tipId, length = chain.size,
            pinned = true, pinX = tw.tx, pinY = tw.ty
        )
    )
    revision += 1
    return null
}

fun DrawingState.removeChain(chainId: Int) {
    if (ikChains.none { it.id == chainId }) return
    beginEdit()
    ikChains.removeAll { it.id == chainId }
    revision += 1
}

fun DrawingState.setAim(id: Int, targetId: Int): String? {
    if (id == targetId) return "Escolhe outro osso."
    if (isDescendant(targetId, id)) return "O alvo não pode ser um osso filho."
    updateBone(id) { it.copy(aimTargetId = targetId) }
    return null
}

fun DrawingState.setDriver(id: Int, driverId: Int): String? {
    if (id == driverId) return "Escolhe outro osso."
    updateBone(id) { it.copy(driverId = driverId) }
    return null
}

// ---------------- Ligação a camadas (Layer Binding) ----------------

fun DrawingState.bindActiveLayer(boneId: Int): String? {
    val l = active ?: return "Não há camada ativa."
    if (l.parentId != com.animstudio.engine.NO_PARENT) {
        return "A camada está dentro de um grupo. Liga o grupo ao osso."
    }
    val b = bones.firstOrNull { it.id == boneId } ?: return "Seleciona um osso."
    if (b.control) return "Ossos de controlo não podem ser ligados a camadas."
    updateActive { it.copy(boundBoneId = boneId) }
    return null
}

fun DrawingState.unbindActiveLayer() {
    val l = active ?: return
    if (l.boundBoneId != NO_BONE) updateActive { it.copy(boundBoneId = NO_BONE) }
}

// ---------------- Toque e arrasto ----------------

fun DrawingState.hitBone(p: Offset, r: Float, posed: Boolean): BoneHit? {
    val worlds = boneWorlds(posed)
    var best: BoneHit? = null
    var bestScore = Float.MAX_VALUE
    for (b in bones) {
        if (!b.visible || (b.shy && !showShy)) continue
        val w = worlds[b.id] ?: continue
        val head = Offset(w.x, w.y)
        val tail = Offset(w.tx, w.ty)
        val bonus = if (b.id == selectedBone) r * 0.5f else 0f
        val dt = (p - tail).getDistance()
        val dh = (p - head).getDistance()
        val db = Skeleton.distToSegment(p, head, tail)
        if (dt <= r && dt - bonus < bestScore) {
            bestScore = dt - bonus
            best = BoneHit(b.id, BonePart.TAIL)
        }
        if (dh <= r && dh - bonus < bestScore) {
            bestScore = dh - bonus
            best = BoneHit(b.id, BonePart.HEAD)
        }
        if (db <= r * 0.6f && db - bonus + r * 0.3f < bestScore) {
            bestScore = db - bonus + r * 0.3f
            best = BoneHit(b.id, BonePart.BODY)
        }
    }
    return best
}

private fun DrawingState.applyPending(targetId: Int) {
    val sel = selectedBone
    if (sel == NO_BONE) return
    rigNotice = when (rigPending) {
        PendingAction.REPARENT ->
            if (reparentBone(sel, targetId)) "" else "Não é possível: o novo pai não pode ser um osso filho."
        PendingAction.AIM -> setAim(sel, targetId) ?: ""
        PendingAction.DRIVER -> setDriver(sel, targetId) ?: ""
        PendingAction.NONE -> ""
    }
}

/** k = píxeis do ecrã por unidade do palco. */
fun DrawingState.rigDown(tool: Tool, p: Offset, k: Float) {
    rigDrag = null
    rigPreview = null
    rigK = k
    val hit = hitBone(p, 28f / k, posedView)

    if (rigPending != PendingAction.NONE) {
        if (hit != null) applyPending(hit.id)
        rigPending = PendingAction.NONE
        return
    }

    when (tool) {
        Tool.BONE_CREATE -> {
            var start = p
            var parent = NO_BONE
            if (hit != null && hit.part == BonePart.TAIL) {
                val w = boneWorlds(false)[hit.id]
                if (w != null) {
                    start = Offset(w.tx, w.ty)
                    parent = hit.id
                }
            }
            rigDrag = RigDrag(RigDragKind.CREATE, NO_BONE, start, parent)
            rigPreview = start to p
        }
        Tool.PT_EDIT -> {
            ptDown(p, k)
        }
        Tool.BONE_CHAIN -> {
            chainTap(p, k)
        }
        Tool.MESH_MOVE, Tool.MESH_PAINT -> {
            meshDown(tool, p, k)
        }
        Tool.BONE_EDIT, Tool.BONE_POSE -> {
            if (hit == null) {
                selectedBone = NO_BONE
                return
            }
            selectedBone = hit.id
            val b = bones.firstOrNull { it.id == hit.id }
            if (b == null || b.locked) return
            val w = boneWorlds(posedView)[hit.id] ?: return
            val head = Offset(w.x, w.y)
            beginEdit()
            rigDrag = if (tool == Tool.BONE_EDIT) {
                if (hit.part == BonePart.TAIL) {
                    RigDrag(RigDragKind.MOVE_TAIL, hit.id, p, NO_BONE)
                } else {
                    RigDrag(RigDragKind.MOVE_HEAD, hit.id, p, NO_BONE, p - head)
                }
            } else {
                if (hit.part == BonePart.HEAD) {
                    RigDrag(RigDragKind.POSE_MOVE, hit.id, p, NO_BONE, p - head)
                } else {
                    RigDrag(RigDragKind.POSE_ROTATE, hit.id, p, NO_BONE)
                }
            }
        }
        else -> {
        }
    }
}

fun DrawingState.rigMove(p: Offset) {
    val d = rigDrag ?: return
    when (d.kind) {
        RigDragKind.CREATE -> rigPreview = d.start to p
        RigDragKind.MOVE_HEAD -> moveBoneRestHead(d.boneId, p - d.grab)
        RigDragKind.MOVE_TAIL -> moveBoneRestTail(d.boneId, p)
        RigDragKind.POSE_ROTATE -> poseRotateBone(d.boneId, p)
        RigDragKind.POSE_MOVE -> poseTranslateBone(d.boneId, p - d.grab)
        RigDragKind.MESH_MOVE -> meshMoveVertex(d.boneId, p)
        RigDragKind.MESH_PAINT -> paintAt(p)
        RigDragKind.PT_MOVE -> ptMove(p)
        RigDragKind.PT_HANDLE_IN -> ptHandleMove(d, p, true)
        RigDragKind.PT_HANDLE_OUT -> ptHandleMove(d, p, false)
        RigDragKind.PT_MARQUEE -> ptMarquee = d.start to p
        RigDragKind.CHAIN_TAP -> {
        }
    }
}

fun DrawingState.rigUp(k: Float) {
    val d = rigDrag
    if (d != null && d.kind == RigDragKind.PT_MARQUEE) {
        ptMarqueeEnd()
    }
    if (d != null && d.kind == RigDragKind.CREATE) {
        val prev = rigPreview
        if (prev != null && (prev.second - prev.first).getDistance() >= 14f / k) {
            createBone(prev.first, prev.second, d.parentId)
        }
    }
    rigDrag = null
    rigPreview = null
}

fun DrawingState.rigCancel() {
    chainTapCancel()
    ptMarquee = null
    rigDrag = null
    rigPreview = null
}

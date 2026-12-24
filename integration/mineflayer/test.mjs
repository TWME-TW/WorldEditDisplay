import mineflayer from 'mineflayer'

const port = Number(process.env.WED_E2E_PORT ?? 25579)
const timeoutMs = 45_000

function waitForMessage(bot, expected) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      bot.removeListener('messagestr', listener)
      reject(new Error(`Timed out waiting for message: ${expected}`))
    }, timeoutMs)
    const listener = (message) => {
      if (!message.includes(expected)) return
      clearTimeout(timeout)
      bot.removeListener('messagestr', listener)
      resolve(message)
    }
    bot.on('messagestr', listener)
  })
}

function waitForTextDisplay(bot) {
  return new Promise((resolve, reject) => {
    const current = Object.values(bot.entities).find(entity => entity.name === 'text_display')
    if (current) {
      resolve(current)
      return
    }
    const timeout = setTimeout(() => {
      bot.removeListener('entitySpawn', listener)
      reject(new Error('Timed out waiting for a WorldEditDisplay text_display entity'))
    }, timeoutMs)
    const listener = (entity) => {
      if (entity.name !== 'text_display') return
      clearTimeout(timeout)
      bot.removeListener('entitySpawn', listener)
      resolve(entity)
    }
    bot.on('entitySpawn', listener)
  })
}

function waitForMetadata(bot, entity, predicate, description) {
  return new Promise((resolve, reject) => {
    if (predicate(entity)) {
      resolve(entity)
      return
    }
    const timeout = setTimeout(() => {
      bot.removeListener('entityUpdate', listener)
      reject(new Error(`Timed out waiting for ${description}`))
    }, timeoutMs)
    const listener = (updated) => {
      if (updated.id !== entity.id || !predicate(updated)) return
      clearTimeout(timeout)
      bot.removeListener('entityUpdate', listener)
      resolve(updated)
    }
    bot.on('entityUpdate', listener)
  })
}

function componentText(component) {
  if (typeof component === 'string') return component
  if (!component || typeof component !== 'object') return ''
  if (typeof component.value === 'string') return component.value
  if (component.type === 'compound' && component.value) {
    const text = componentText(component.value.text)
    const extra = Array.isArray(component.value.extra)
      ? component.value.extra.map(componentText).join('')
      : ''
    return text + extra
  }
  if (typeof component.text === 'string') return component.text
  if (Array.isArray(component.extra)) return component.extra.map(componentText).join('')
  return ''
}

function rotateVector(quaternion, vector) {
  const cross = (a, b) => ({
    x: a.y * b.z - a.z * b.y,
    y: a.z * b.x - a.x * b.z,
    z: a.x * b.y - a.y * b.x
  })
  const axis = { x: quaternion.x, y: quaternion.y, z: quaternion.z }
  const twiceCross = cross(axis, vector)
  for (const coordinate of ['x', 'y', 'z']) twiceCross[coordinate] *= 2
  const correction = cross(axis, twiceCross)
  return {
    x: vector.x + quaternion.w * twiceCross.x + correction.x,
    y: vector.y + quaternion.w * twiceCross.y + correction.y,
    z: vector.z + quaternion.w * twiceCross.z + correction.z
  }
}

function assertSelectionGeometry(bot, bounds) {
  const metadataKeys = bot.registry.entitiesByName.text_display.metadataKeys
  const index = Object.fromEntries(['text', 'translation', 'scale', 'left_rotation', 'right_rotation']
    .map(key => [key, metadataKeys.indexOf(key)]))
  if (Object.values(index).some(value => value < 0)) {
    throw new Error(`Mineflayer lacks Text Display geometry metadata: ${JSON.stringify(index)}`)
  }

  // Vanilla 26.2/26.3 render a single-space background with a 4-pixel width
  // and a 9-pixel height. These are its corners after the client's fixed
  // 180-degree Y rotation, -0.025 scale, and text offset.
  const corners = [
    { x: -0.05, y: 0, z: 0 },
    { x: 0.075, y: 0, z: 0 },
    { x: -0.05, y: 0.25, z: 0 },
    { x: 0.075, y: 0.25, z: 0 }
  ]
  const tolerance = 0.15
  let checked = 0

  for (const entity of Object.values(bot.entities)) {
    if (entity.name !== 'text_display' || componentText(entity.metadata[index.text]) !== ' ') continue
    const translation = entity.metadata[index.translation]
    const scale = entity.metadata[index.scale]
    const left = entity.metadata[index.left_rotation]
    const right = entity.metadata[index.right_rotation] ?? { x: 0, y: 0, z: 0, w: 1 }
    if (![translation, scale, left, right].every(value => value
      && Object.values(value).every(Number.isFinite))) {
      throw new Error(`Text Display ${entity.id} has incomplete transformation metadata`)
    }

    for (const corner of corners) {
      const local = rotateVector(right, corner)
      local.x *= scale.x
      local.y *= scale.y
      local.z *= scale.z
      const transformed = rotateVector(left, local)
      const world = {
        x: entity.position.x + translation.x + transformed.x,
        y: entity.position.y + translation.y + transformed.y,
        z: entity.position.z + translation.z + transformed.z
      }
      for (const coordinate of ['x', 'y', 'z']) {
        if (world[coordinate] < bounds[coordinate] - tolerance
            || world[coordinate] > bounds[coordinate] + bounds.size + tolerance) {
          throw new Error(`Text Display ${entity.id} extends outside the selection: ${JSON.stringify({ world, bounds, position: entity.position, translation, scale, left, right, corner })}`)
        }
      }
    }
    checked++
  }

  if (checked === 0) throw new Error('No single-space Text Display shapes were available for geometry verification')
  return checked
}

function waitForTextDisplayText(bot, expected) {
  const textIndex = bot.registry.entitiesByName.text_display.metadataKeys.indexOf('text')
  if (textIndex < 0) {
    return Promise.reject(new Error('Mineflayer registry does not expose Text Display text metadata'))
  }

  return new Promise((resolve, reject) => {
    const matches = entity => entity.name === 'text_display'
      && componentText(entity.metadata[textIndex]) === expected
    const current = Object.values(bot.entities).find(matches)
    if (current) {
      resolve(current)
      return
    }

    const timeout = setTimeout(() => {
      bot.removeListener('entitySpawn', listener)
      bot.removeListener('entityUpdate', listener)
      const displays = Object.values(bot.entities)
        .filter(entity => entity.name === 'text_display')
      const uniqueTexts = [...new Map(displays
        .map(entity => ({
          id: entity.id,
          parsed: componentText(entity.metadata[textIndex]),
          raw: entity.metadata[textIndex]
        }))
        .filter(entry => entry.raw !== undefined)
        .map(entry => [JSON.stringify(entry.raw), entry]))
        .values()]
      reject(new Error(`Timed out waiting for shared label text: ${expected}; displays=${displays.length}; uniqueTexts=${JSON.stringify(uniqueTexts)}`))
    }, timeoutMs)
    const listener = entity => {
      if (!matches(entity)) return
      clearTimeout(timeout)
      bot.removeListener('entitySpawn', listener)
      bot.removeListener('entityUpdate', listener)
      resolve(entity)
    }
    bot.on('entitySpawn', listener)
    bot.on('entityUpdate', listener)
  })
}

function waitForTextDisplayCount(bot, expectedMinimum) {
  const count = () => Object.values(bot.entities)
    .filter(entity => entity.name === 'text_display')
    .length

  return new Promise((resolve, reject) => {
    const current = count()
    if (current >= expectedMinimum) {
      resolve(current)
      return
    }

    const timeout = setTimeout(() => {
      bot.removeListener('entitySpawn', listener)
      reject(new Error(`Timed out waiting for ${expectedMinimum} Text Display entities; received ${count()}`))
    }, timeoutMs)
    const listener = entity => {
      if (entity.name !== 'text_display') return
      const currentCount = count()
      if (currentCount < expectedMinimum) return
      clearTimeout(timeout)
      bot.removeListener('entitySpawn', listener)
      resolve(currentCount)
    }
    bot.on('entitySpawn', listener)
  })
}

function waitForEntitiesGone(bot, entities) {
  const entityIds = entities.map(entity => entity.id)
  const remaining = () => entityIds.filter(id => bot.entities[id]).length

  return new Promise((resolve, reject) => {
    const finish = () => {
      if (remaining() !== 0) return false
      clearTimeout(timeout)
      clearInterval(poll)
      bot.removeListener('entityGone', listener)
      resolve()
      return true
    }
    const timeout = setTimeout(() => {
      clearInterval(poll)
      bot.removeListener('entityGone', listener)
      reject(new Error(`Timed out waiting for ${entityIds.length} shared entities to disappear; remaining=${remaining()}`))
    }, timeoutMs)
    const listener = () => finish()
    const poll = setInterval(() => finish(), 50)
    bot.on('entityGone', listener)
    finish()
  })
}

function waitForCuiPayload(bot, expected) {
  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => {
      bot._client.removeListener('custom_payload', listener)
      reject(new Error(`Timed out waiting for WorldEditCUI payload: ${expected}`))
    }, timeoutMs)
    const listener = (packet) => {
      if (packet.channel !== 'worldedit:cui' || packet.data.toString('utf8') !== expected) return
      clearTimeout(timeout)
      bot._client.removeListener('custom_payload', listener)
      resolve(packet)
    }
    bot._client.on('custom_payload', listener)
  })
}

function collectCuiPayloads(bot) {
  const payloads = []
  const listener = packet => {
    if (packet.channel === 'worldedit:cui') payloads.push(packet.data.toString('utf8'))
  }
  bot._client.on('custom_payload', listener)
  return {
    payloads,
    stop: () => bot._client.removeListener('custom_payload', listener)
  }
}

function textDisplayIds(bot) {
  return Object.values(bot.entities)
    .filter(entity => entity.name === 'text_display')
    .map(entity => entity.id)
}

async function readCuiState(bot, settled = false) {
  const stateMessage = waitForMessage(bot, 'WED_CUI_STATE:')
  bot.chat(`/wedtest cui-state${settled ? ' settled' : ''}`)
  const message = await stateMessage
  const state = message
    .substring(message.indexOf('WED_CUI_STATE:') + 'WED_CUI_STATE:'.length)
    .trim()
    .split(':')
  if (state.length !== 4
      || !['true', 'false'].includes(state[0])
      || !['true', 'false'].includes(state[1])
      || !['true', 'false'].includes(state[2])) {
    throw new Error(`WorldEditDisplay reported invalid CUI state: ${message}`)
  }
  const entityCount = Number(state[3])
  if (!Number.isInteger(entityCount)) {
    throw new Error(`WorldEditDisplay reported invalid CUI entity count: ${message}`)
  }
  return {
    cuiEnabled: state[0] === 'true',
    renderingEnabled: state[1] === 'true',
    serverRendererForced: state[2] === 'true',
    entityCount
  }
}

function sendCuiHandshake(bot) {
  bot._client.write('custom_payload', {
    channel: 'worldedit:cui',
    data: Buffer.from('v|4', 'utf8')
  })
}

// What WorldEdit's Fabric/NeoForge mod does without WorldEditCUI installed (#71).
function registerCuiChannelOnly(bot) {
  bot._client.write('custom_payload', {
    channel: 'minecraft:register',
    data: Buffer.from('worldedit:cui\0', 'utf8')
  })
}

function createAndSpawnBot(username) {
  const bot = mineflayer.createBot({
    host: '127.0.0.1',
    port,
    username,
    version: '1.21.11',
    auth: 'offline'
  })

  return new Promise((resolve, reject) => {
    const timeout = setTimeout(() => fail(new Error(`Timed out waiting for ${username} spawn`)), timeoutMs)
    const cleanup = () => {
      clearTimeout(timeout)
      bot.removeListener('spawn', spawned)
      bot.removeListener('error', fail)
      bot.removeListener('kicked', kicked)
    }
    const spawned = () => {
      cleanup()
      resolve(bot)
    }
    const fail = error => {
      cleanup()
      reject(error)
    }
    const kicked = reason => fail(new Error(`${username} was kicked: ${reason}`))
    bot.once('spawn', spawned)
    bot.once('error', fail)
    bot.once('kicked', kicked)
  })
}

const bots = []
const fatal = (error) => {
  console.error(error)
  process.exitCode = 1
  for (const bot of bots) bot.quit('e2e failed')
}

try {
  const sharer = await createAndSpawnBot('WEDSharer')
  bots.push(sharer)
  const viewer = await createAndSpawnBot('WEDViewer')
  bots.push(viewer)

  sharer.once('error', fatal)
  sharer.once('kicked', reason => fatal(new Error(`WEDSharer was kicked: ${reason}`)))
  viewer.once('error', fatal)
  viewer.once('kicked', reason => fatal(new Error(`WEDViewer was kicked: ${reason}`)))

  const debugEnabledMessage = waitForMessage(sharer, 'Debug mode enabled')
  sharer.chat('/wedisplay debug')
  await debugEnabledMessage

  const fillEnabledMessage = waitForMessage(sharer, 'Set cuboid.fill_enabled = true')
  sharer.chat('/wedisplay set cuboid fill_enabled true')
  await fillEnabledMessage

  const readyMessage = waitForMessage(sharer, 'WED_READY:')
  const boundsMessage = waitForMessage(sharer, 'WED_SELECTION_BOUNDS:')
  const retainedLineCountMessage = waitForMessage(sharer, 'Retained line shapes:')
  const retainedLinePassMessage = waitForMessage(sharer, 'Last line pass reused/moved/spawned/removed:')
  sharer.chat('/wedtest')
  const ready = await readyMessage
  const boundsValues = (await boundsMessage)
    .split('WED_SELECTION_BOUNDS:')[1].trim().split(':').map(Number)
  if (boundsValues.length !== 4 || boundsValues.some(value => !Number.isInteger(value))) {
    throw new Error(`Invalid selection bounds: ${JSON.stringify(boundsValues)}`)
  }
  const [boundsX, boundsY, boundsZ, boundsSize] = boundsValues
  const bounds = { x: boundsX, y: boundsY, z: boundsZ, size: boundsSize }
  await Promise.all([retainedLineCountMessage, retainedLinePassMessage])

  const state = ready
    .substring(ready.indexOf('WED_READY:') + 'WED_READY:'.length)
    .trim()
    .split(':')
    .map(Number)
  if (state.length !== 6 || state.some(value => !Number.isInteger(value))) {
    throw new Error(`WorldEditDisplay reported an invalid entity count: ${ready}`)
  }
  const [entityCount, retainedLineCount, retainedLineEntityCount, reusedLines, spawnedLines, removedLines] = state
  if (entityCount <= 0 || retainedLineCount <= 0 || retainedLineEntityCount <= 0) {
    throw new Error(`WorldEditDisplay reported invalid retained renderer state: ${ready}`)
  }
  if (reusedLines <= 0 || spawnedLines !== 0 || removedLines !== 0) {
    throw new Error(`WorldEditDisplay did not reuse the retained VirtualEntities shapes: ${ready}`)
  }

  const entity = await waitForTextDisplay(sharer)
  const translationIndex = sharer.registry.entitiesByName.text_display.metadataKeys.indexOf('translation')
  if (translationIndex < 0) {
    throw new Error('Mineflayer registry does not expose Text Display translation metadata')
  }
  await waitForMetadata(
    sharer,
    entity,
    current => Number.isFinite(current.metadata[translationIndex]?.x),
    'WorldEditDisplay Text Display translation metadata'
  )

  const visibleTextDisplays = Object.values(sharer.entities)
    .filter(current => current.name === 'text_display')
    .length
  if (visibleTextDisplays <= 0) {
    throw new Error('WorldEditDisplay did not leave any visible Text Display entities')
  }
  const checkedShapeGeometry = assertSelectionGeometry(sharer, bounds)
  if (checkedShapeGeometry < retainedLineEntityCount + 12) {
    throw new Error(`Expected to verify six double-sided cuboid fill faces as well as ${retainedLineEntityCount} lines; checked ${checkedShapeGeometry} shapes`)
  }

  const inviteReceived = waitForMessage(viewer, 'wants to share their selection with you')
  sharer.chat('/wedisplay share invite WEDViewer')
  await inviteReceived

  const sharedLabelPromise = waitForTextDisplayText(viewer, 'WEDSharer')
  const acceptedMessage = waitForMessage(viewer, 'You are now viewing WEDSharer')
  viewer.chat('/wedisplay share accept WEDSharer')
  await acceptedMessage
  const sharedLabel = await sharedLabelPromise
  // SharedRenderSettings intentionally omits fill faces, so the shared viewer
  // receives the retained lines, their root anchors, and the sharer label.
  const viewerTextDisplays = await waitForTextDisplayCount(
    viewer, retainedLineEntityCount + retainedLineCount + 1)

  const sharedEntities = Object.values(viewer.entities)
    .filter(current => current.name === 'text_display')
  if (sharedEntities.length === 0) {
    throw new Error('WorldEditDisplay did not expose shared Text Display entities to the viewer')
  }
  const deselectedEntitiesGone = waitForEntitiesGone(viewer, sharedEntities)
  sharer.chat('/wedtest deselect')
  await deselectedEntitiesGone

  // The share relationship remains active, so a later selection must become visible again.
  const reselectedSharedLabelPromise = waitForTextDisplayText(viewer, 'WEDSharer')
  const reselectedMessage = waitForMessage(sharer, 'WED_READY:')
  sharer.chat('/wedtest')
  await reselectedSharedLabelPromise
  await reselectedMessage

  // WorldEdit sends the whole selection again for //shift. Lines must be moved, not respawned.
  const idsBeforeShift = textDisplayIds(sharer)
  const shiftedPass = waitForMessage(sharer, 'Last line pass reused/moved/spawned/removed:')
  const corner = [bounds.x + 1, bounds.y, bounds.z]
  const oppositeCorner = corner.map(value => value + bounds.size - 1)
  sharer.chat(`/wedtest send s|cuboid p|0|${corner.join('|')}|1 p|1|${oppositeCorner.join('|')}|1`)
  const shiftedCounts = (await shiftedPass).match(/(\d+)\D+(\d+)\D+(\d+)\D+(\d+)\D*$/)?.slice(1).map(Number)
  if (!shiftedCounts || shiftedCounts[1] !== retainedLineCount || shiftedCounts[2] !== 0 || shiftedCounts[3] !== 0) {
    throw new Error(`Shifting the selection did not move all ${retainedLineCount} lines: ${JSON.stringify(shiftedCounts)}`)
  }
  const keptIds = new Set(textDisplayIds(sharer))
  const keptAfterShift = idsBeforeShift.filter(id => keptIds.has(id)).length
  if (keptAfterShift < retainedLineEntityCount) {
    throw new Error(`Shifting the selection respawned entities: kept ${keptAfterShift} of ${idsBeforeShift.length}`)
  }

  const regularClientCuiState = await readCuiState(sharer)
  if (regularClientCuiState.cuiEnabled) {
    throw new Error('WorldEditDisplay mistook its silent server handshake for a client-side CUI')
  }

  registerCuiChannelOnly(sharer)
  const registeredOnlyCuiState = await readCuiState(sharer)
  if (registeredOnlyCuiState.cuiEnabled || registeredOnlyCuiState.entityCount === 0) {
    throw new Error(`WorldEditDisplay handed off to a client that only registered worldedit:cui: ${JSON.stringify(registeredOnlyCuiState)}`)
  }

  const cuiClient = await createAndSpawnBot('WEDCUI')
  bots.push(cuiClient)
  cuiClient.once('error', fatal)
  cuiClient.once('kicked', reason => fatal(new Error(`WEDCUI was kicked: ${reason}`)))

  const cuiRendererReadyMessage = waitForMessage(cuiClient, 'WED_READY:')
  cuiClient.chat('/wedtest')
  const cuiRendererReady = await cuiRendererReadyMessage
  const cuiRendererEntityCount = Number(
    cuiRendererReady
      .substring(cuiRendererReady.indexOf('WED_READY:') + 'WED_READY:'.length)
      .trim()
      .split(':')[0]
  )
  if (!Number.isInteger(cuiRendererEntityCount) || cuiRendererEntityCount <= 0) {
    throw new Error(`WorldEditDisplay did not render for a client before its CUI handshake: ${cuiRendererReady}`)
  }

  const handoffNoticeMessage = waitForMessage(cuiClient, 'WorldEditCUI detected')
  sendCuiHandshake(cuiClient)
  const nativeCuiState = await readCuiState(cuiClient)
  await handoffNoticeMessage
  if (!nativeCuiState.cuiEnabled
      || !nativeCuiState.renderingEnabled
      || nativeCuiState.serverRendererForced
      || nativeCuiState.entityCount !== 0) {
    throw new Error(`WorldEditDisplay did not hand rendering over to the native CUI: ${JSON.stringify(nativeCuiState)}`)
  }

  const forwardedCuiPayload = waitForCuiPayload(cuiClient, 'u|0')
  cuiClient.chat('/wedtest cui-forward')
  await forwardedCuiPayload

  // Reproduce the reported failure: native CUI is detected before WED has ever
  // cached a selection. The selection is forwarded to the client, so WED still
  // has zero entities when /wedtest finishes.
  const overrideClient = await createAndSpawnBot('WEDOverride')
  bots.push(overrideClient)
  overrideClient.once('error', fatal)
  overrideClient.once('kicked', reason => fatal(new Error(`WEDOverride was kicked: ${reason}`)))

  sendCuiHandshake(overrideClient)
  const overrideNativeState = await readCuiState(overrideClient)
  if (!overrideNativeState.cuiEnabled
      || !overrideNativeState.renderingEnabled
      || overrideNativeState.serverRendererForced
      || overrideNativeState.entityCount !== 0) {
    throw new Error(`WorldEditDisplay did not start WEDOverride in native CUI mode: ${JSON.stringify(overrideNativeState)}`)
  }

  const uncachedSelectionMessage = waitForMessage(overrideClient, 'WED_READY:')
  overrideClient.chat('/wedtest')
  const uncachedSelection = await uncachedSelectionMessage
  const uncachedEntityCount = Number(
    uncachedSelection
      .substring(uncachedSelection.indexOf('WED_READY:') + 'WED_READY:'.length)
      .trim()
      .split(':')[0]
  )
  if (!Number.isInteger(uncachedEntityCount) || uncachedEntityCount !== 0) {
    throw new Error(`WorldEditDisplay unexpectedly cached a native-CUI-only selection: ${uncachedSelection}`)
  }

  const overrideEnabledMessage = waitForMessage(overrideClient, 'selection rendering enabled')
  const overrideTextDisplay = waitForTextDisplay(overrideClient)
  const takeover = collectCuiPayloads(overrideClient)
  overrideClient.chat('/wedisplay toggle')
  await overrideEnabledMessage
  await overrideTextDisplay
  takeover.stop()
  // The client mod keeps its regions until it is told to drop them (#72).
  if (takeover.payloads.join() !== 's|clear,+s|clear') {
    throw new Error(`Taking over from the client mod must clear its regions and send nothing else: ${JSON.stringify(takeover.payloads)}`)
  }

  const forcedRendererState = await readCuiState(overrideClient)
  if (!forcedRendererState.cuiEnabled
      || !forcedRendererState.renderingEnabled
      || !forcedRendererState.serverRendererForced
      || forcedRendererState.entityCount <= 0) {
    throw new Error(`Manual WED override did not refresh and render the current selection: ${JSON.stringify(forcedRendererState)}`)
  }

  sendCuiHandshake(overrideClient)
  const forcedAfterCuiRefreshState = await readCuiState(overrideClient, true)
  if (!forcedAfterCuiRefreshState.cuiEnabled
      || !forcedAfterCuiRefreshState.renderingEnabled
      || !forcedAfterCuiRefreshState.serverRendererForced
      || forcedAfterCuiRefreshState.entityCount <= 0) {
    throw new Error(`Later CUI handshake cleared the manual WED override: ${JSON.stringify(forcedAfterCuiRefreshState)}`)
  }

  // The manual override must survive a reconnect (e.g. a Velocity server switch).
  overrideClient.quit('reconnect')
  await new Promise(resolve => setTimeout(resolve, 2_000))
  const reconnectedClient = await createAndSpawnBot('WEDOverride')
  bots.push(reconnectedClient)
  reconnectedClient.once('error', fatal)
  reconnectedClient.once('kicked', reason => fatal(new Error(`WEDOverride was kicked after reconnect: ${reason}`)))

  sendCuiHandshake(reconnectedClient)
  const reconnectedSelectionMessage = waitForMessage(reconnectedClient, 'WED_READY:')
  reconnectedClient.chat('/wedtest')
  await reconnectedSelectionMessage
  const reconnectedState = await readCuiState(reconnectedClient, true)
  if (!reconnectedState.cuiEnabled
      || !reconnectedState.renderingEnabled
      || !reconnectedState.serverRendererForced
      || reconnectedState.entityCount <= 0) {
    throw new Error(`Manual WED override was not restored after reconnect: ${JSON.stringify(reconnectedState)}`)
  }

  const overrideDisabledMessage = waitForMessage(reconnectedClient, 'selection rendering disabled')
  const releasedSelectionPayload = waitForCuiPayload(reconnectedClient, 's|cuboid')
  reconnectedClient.chat('/wedisplay toggle')
  await overrideDisabledMessage
  await releasedSelectionPayload
  const releasedRendererState = await readCuiState(reconnectedClient)
  if (!releasedRendererState.cuiEnabled
      || releasedRendererState.renderingEnabled
      || releasedRendererState.serverRendererForced
      || releasedRendererState.entityCount !== 0) {
    throw new Error(`Manual WED override did not release back to native CUI: ${JSON.stringify(releasedRendererState)}`)
  }

  // New CUI messages while earlier ones are being rendered must not leave entities behind.
  const churnClient = await createAndSpawnBot('WEDChurn')
  bots.push(churnClient)
  churnClient.once('error', fatal)
  churnClient.once('kicked', reason => fatal(new Error(`WEDChurn was kicked: ${reason}`)))
  const churnDone = waitForMessage(churnClient, 'WED_CHURN_DONE')
  const churnRendered = waitForTextDisplay(churnClient)
  churnClient.chat('/wedtest churn 200')
  await churnRendered
  await churnDone
  await new Promise(resolve => setTimeout(resolve, 1_000))
  const leftAfterChurn = textDisplayIds(churnClient).length
  if (leftAfterChurn !== 0) {
    throw new Error(`${leftAfterChurn} Text Display entities were left behind after rapid selection updates`)
  }

  console.log(JSON.stringify({
    managerInitialized: true,
    rendererEntities: entityCount,
    retainedLineCount,
    retainedLineEntityCount,
    retainedLinePass: { reusedLines, spawnedLines, removedLines },
    debugMessagesObserved: true,
    visibleTextDisplays,
    checkedShapeGeometry,
    sharedViewerTextDisplays: viewerTextDisplays,
    sharedLabelEntityId: sharedLabel.id,
    sharedLabelText: 'WEDSharer',
    deselectedSharedEntitiesCleared: true,
    sharedSelectionRenderedAgain: true,
    shiftedLinesMoved: shiftedCounts[1],
    entitiesKeptAfterShift: keptAfterShift,
    takeoverClearedClientMod: true,
    leftAfterChurn,
    regularClientCuiDetected: regularClientCuiState.cuiEnabled,
    registeredOnlyCuiDetected: registeredOnlyCuiState.cuiEnabled,
    nativeCuiDetected: nativeCuiState.cuiEnabled,
    nativeCuiRendererCleared: nativeCuiState.entityCount === 0,
    nativeCuiHandoffNoticeShown: true,
    nativeCuiPayloadForwarded: true,
    manualOverrideRefreshedSelection: forcedRendererState.entityCount > 0,
    manualOverrideSurvivedCuiRefresh: forcedAfterCuiRefreshState.entityCount > 0,
    manualOverrideRestoredAfterReconnect: reconnectedState.entityCount > 0,
    manualOverrideReleasedSelectionToNativeCui: true,
    manualOverrideReleasedToNativeCui: releasedRendererState.entityCount === 0,
    translation: entity.metadata[translationIndex]
  }))
  sharer.quit('e2e complete')
  viewer.quit('e2e complete')
  cuiClient.quit('e2e complete')
  reconnectedClient.quit('e2e complete')
  churnClient.quit('e2e complete')
} catch (error) {
  fatal(error)
}

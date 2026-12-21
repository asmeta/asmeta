asm LandingSetMonitoring
import ../../StandardLibrary
signature:
 enum domain LandingSet = {FRONT | LEFT | RIGHT}
 enum domain SensorChannel = {SENSORONE | SENSORTWO | SENSORTHREE}
 enum domain Handle = {UP | DOWN}
 enum domain Door = {CLOSED | OPENING | OPEN | CLOSING}
 enum domain Gear = {EXTENDED | EXTENDING | RETRACTED | RETRACTING}
 enum domain Phase = {IDLE | START | OPEN_DOOR | MOVE_GEAR | STOP_GEAR | CLOSE_DOOR | STOP_GENERAL}
 monitored doorBlocked: LandingSet -> Boolean
 monitored gearBlocked: LandingSet -> Boolean
 monitored handle: Handle
 monitored onGround: LandingSet -> Boolean
 controlled door: LandingSet -> Door
 controlled gear: LandingSet -> Gear
 controlled phase: Phase
 controlled openAge: Integer
 controlled closeAge: Integer
 controlled retractAge: Integer
 controlled extendAge: Integer
 controlled anomaly: Boolean
 derived generalEV: Boolean
 derived openEV: Boolean
 derived closeEV: Boolean
 derived extendEV: Boolean
 derived retractEV: Boolean
 derived doorCylinder: LandingSet -> Door
 derived gearCylinder: LandingSet -> Gear
 derived doorClosedSensor: Prod(LandingSet,SensorChannel) -> Boolean
 derived doorOpenSensor: Prod(LandingSet,SensorChannel) -> Boolean
 derived gearExtendedSensor: Prod(LandingSet,SensorChannel) -> Boolean
 derived gearRetractedSensor: Prod(LandingSet,SensorChannel) -> Boolean
 derived shockSensor: Prod(LandingSet,SensorChannel) -> Boolean
 derived pressureSensor: SensorChannel -> Boolean
 derived handleSensor: SensorChannel -> Handle
 derived allFlight: Boolean
 definitions:
 function doorClosedSensor($x in LandingSet,$s in SensorChannel) = door($x) = CLOSED
 function doorOpenSensor($x in LandingSet,$s in SensorChannel) = door($x) = OPEN
 function gearExtendedSensor($x in LandingSet,$s in SensorChannel) = gear($x) = EXTENDED
 function gearRetractedSensor($x in LandingSet,$s in SensorChannel) = gear($x) = RETRACTED
 function shockSensor($x in LandingSet,$s in SensorChannel) = onGround($x)
 function pressureSensor($s in SensorChannel) = generalEV
 function handleSensor($s in SensorChannel) = handle
 function allFlight = (forall $x in LandingSet with not onGround($x))
 function generalEV = phase != IDLE
 function openEV = phase = OPEN_DOOR or phase = MOVE_GEAR or phase = STOP_GEAR
 function closeEV = phase = CLOSE_DOOR
 function extendEV = phase = MOVE_GEAR and handle = DOWN and (gear(FRONT) = RETRACTED or gear(FRONT) = EXTENDING or gear(FRONT) = RETRACTING)
 function retractEV = phase = MOVE_GEAR and handle = UP and allFlight and (gear(FRONT) = EXTENDED or gear(FRONT) = RETRACTING or gear(FRONT) = EXTENDING)
 function doorCylinder($x in LandingSet) = door($x)
 function gearCylinder($x in LandingSet) = gear($x)
 main rule r_Main =
 par
  if openEV then openAge := openAge + 1 else openAge := 0 endif
  if closeEV then closeAge := closeAge + 1 else closeAge := 0 endif
  if retractEV then retractAge := retractAge + 1 else retractAge := 0 endif
  if extendEV then extendAge := extendAge + 1 else extendAge := 0 endif
  if (openEV and openAge >= 7 and ((doorClosedSensor(FRONT,SENSORONE) or not doorOpenSensor(FRONT,SENSORONE)) or (doorClosedSensor(LEFT,SENSORONE) or not doorOpenSensor(LEFT,SENSORONE)) or (doorClosedSensor(RIGHT,SENSORONE) or not doorOpenSensor(RIGHT,SENSORONE)))) or
     (closeEV and closeAge >= 7 and ((doorOpenSensor(FRONT,SENSORONE) or not doorClosedSensor(FRONT,SENSORONE)) or (doorOpenSensor(LEFT,SENSORONE) or not doorClosedSensor(LEFT,SENSORONE)) or (doorOpenSensor(RIGHT,SENSORONE) or not doorClosedSensor(RIGHT,SENSORONE)))) or
     (retractEV and retractAge >= 7 and ((gearExtendedSensor(FRONT,SENSORONE)) or (gearExtendedSensor(LEFT,SENSORONE)) or (gearExtendedSensor(RIGHT,SENSORONE)))) or
     (retractEV and retractAge >= 10 and ((not gearRetractedSensor(FRONT,SENSORONE)) or (not gearRetractedSensor(LEFT,SENSORONE)) or (not gearRetractedSensor(RIGHT,SENSORONE)))) or
     (extendEV and extendAge >= 7 and ((gearRetractedSensor(FRONT,SENSORONE)) or (gearRetractedSensor(LEFT,SENSORONE)) or (gearRetractedSensor(RIGHT,SENSORONE)))) or
     (extendEV and extendAge >= 10 and ((not gearExtendedSensor(FRONT,SENSORONE)) or (not gearExtendedSensor(LEFT,SENSORONE)) or (not gearExtendedSensor(RIGHT,SENSORONE)))) then anomaly := true endif
  forall $x in LandingSet do
   par
    if not doorBlocked($x) then
    if phase = OPEN_DOOR then
     if door($x) = CLOSED or door($x) = CLOSING then door($x) := OPENING
     else if door($x) = OPENING then door($x) := OPEN endif endif
    else if phase = CLOSE_DOOR and not ((handle = UP and gear(FRONT) != RETRACTED and allFlight) or (handle = DOWN and gear(FRONT) != EXTENDED)) then
     if door($x) = OPEN then door($x) := CLOSING
     else if door($x) = CLOSING then door($x) := CLOSED endif endif
    endif endif
    endif
    if not gearBlocked($x) then
    if phase = MOVE_GEAR then
     if handle = UP and allFlight then
      if gear($x) != RETRACTED then
       if gear($x) = RETRACTING then gear($x) := RETRACTED else gear($x) := RETRACTING endif
      endif
     else if handle = DOWN then
      if gear($x) != EXTENDED then
       if gear($x) = EXTENDING then gear($x) := EXTENDED else gear($x) := EXTENDING endif
      endif
     endif endif
    endif
    endif
   endpar
  switch phase
   case IDLE:
    if (handle = UP and gear(FRONT) = EXTENDED) or (handle = DOWN and gear(FRONT) = RETRACTED) then phase := START endif
   case START: phase := OPEN_DOOR
   case OPEN_DOOR:
    if (forall $openSet in LandingSet with door($openSet) = OPEN) then
     if (handle = UP and gear(FRONT) != RETRACTED and allFlight) or (handle = DOWN and gear(FRONT) != EXTENDED) then phase := MOVE_GEAR else phase := STOP_GEAR endif
    endif
   case MOVE_GEAR:
    if (handle = UP and gear(FRONT) = RETRACTED) or (handle = DOWN and gear(FRONT) = EXTENDED) or (handle = UP and not allFlight and (gear(FRONT) = EXTENDED or gear(FRONT) = RETRACTED)) then phase := STOP_GEAR endif
   case STOP_GEAR:
    if (handle = UP and gear(FRONT) != RETRACTED and allFlight) or (handle = DOWN and gear(FRONT) != EXTENDED) then phase := MOVE_GEAR else phase := CLOSE_DOOR endif
   case CLOSE_DOOR:
    if (handle = UP and gear(FRONT) != RETRACTED and allFlight) or (handle = DOWN and gear(FRONT) != EXTENDED) then phase := OPEN_DOOR
    else if (forall $closedSet in LandingSet with door($closedSet) = CLOSED) then phase := STOP_GENERAL endif endif
   case STOP_GENERAL:
    if (handle = UP and gear(FRONT) != RETRACTED and allFlight) or (handle = DOWN and gear(FRONT) != EXTENDED) then phase := OPEN_DOOR else phase := IDLE endif
  endswitch
 endpar
 default init s0:
 function door($x in LandingSet) = CLOSED
 function gear($x in LandingSet) = EXTENDED
 function phase = IDLE

 function openAge = 0
 function closeAge = 0
 function retractAge = 0
 function extendAge = 0
 function anomaly = false

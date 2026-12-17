asm F2
import ../StandardLibrary
import ../LTLLibrary
signature:
 enum domain SensorChannel = {SENSORONE | SENSORTWO | SENSORTHREE}
 enum domain Handle = {UP | DOWN}
 enum domain Door = {CLOSED | OPENING | OPEN | CLOSING}
 enum domain Gear = {EXTENDED | EXTENDING | RETRACTED | RETRACTING}
 enum domain Phase = {IDLE | START | OPEN_DOOR | MOVE_GEAR | STOP_GEAR | CLOSE_DOOR | STOP_GENERAL}
 monitored handle: Handle
 monitored onGround: Boolean
 controlled door: Door
 controlled gear: Gear
 controlled phase: Phase
 derived generalEV: Boolean
 derived openEV: Boolean
 derived closeEV: Boolean
 derived extendEV: Boolean
 derived retractEV: Boolean
 derived doorCylinder: Door
 derived gearCylinder: Gear
 derived doorClosedSensor: SensorChannel -> Boolean
 derived doorOpenSensor: SensorChannel -> Boolean
 derived gearExtendedSensor: SensorChannel -> Boolean
 derived gearRetractedSensor: SensorChannel -> Boolean
 derived shockSensor: SensorChannel -> Boolean
 derived pressureSensor: SensorChannel -> Boolean
 derived handleSensor: SensorChannel -> Handle
 definitions:
 function doorClosedSensor($s in SensorChannel) = door = CLOSED
 function doorOpenSensor($s in SensorChannel) = door = OPEN
 function gearExtendedSensor($s in SensorChannel) = gear = EXTENDED
 function gearRetractedSensor($s in SensorChannel) = gear = RETRACTED
 function shockSensor($s in SensorChannel) = onGround
 function pressureSensor($s in SensorChannel) = generalEV
 function handleSensor($s in SensorChannel) = handle
 function generalEV = phase != IDLE
 function openEV = phase = OPEN_DOOR or phase = MOVE_GEAR or phase = STOP_GEAR
 function closeEV = phase = CLOSE_DOOR
 function extendEV = phase = MOVE_GEAR and handle = DOWN and (gear = RETRACTED or gear = EXTENDING or gear = RETRACTING)
 function retractEV = phase = MOVE_GEAR and handle = UP and not onGround and (gear = EXTENDED or gear = RETRACTING or gear = EXTENDING)
 function doorCylinder = door
 function gearCylinder = gear
 main rule r_Main =
 switch phase
 case IDLE:
  if (handle = UP and gear = EXTENDED) or (handle = DOWN and gear = RETRACTED) then phase := START endif
 case START: phase := OPEN_DOOR
 case OPEN_DOOR:
  if door = CLOSED or door = CLOSING then door := OPENING
  else if door = OPENING then door := OPEN
  else if door = OPEN then
   if (handle = UP and gear != RETRACTED and not onGround) or (handle = DOWN and gear != EXTENDED) then phase := MOVE_GEAR
   else phase := STOP_GEAR endif
  endif endif endif
 case MOVE_GEAR:
  if handle = UP and not onGround then
   if gear = RETRACTED then phase := STOP_GEAR
   else if gear = RETRACTING then gear := RETRACTED else gear := RETRACTING endif endif
  else if handle = DOWN then
   if gear = EXTENDED then phase := STOP_GEAR
   else if gear = EXTENDING then gear := EXTENDED else gear := EXTENDING endif endif
  else if gear = EXTENDED or gear = RETRACTED then phase := STOP_GEAR endif endif endif
 case STOP_GEAR:
  if (handle = UP and gear != RETRACTED and not onGround) or (handle = DOWN and gear != EXTENDED) then phase := MOVE_GEAR else phase := CLOSE_DOOR endif
 case CLOSE_DOOR:
  if (handle = UP and gear != RETRACTED and not onGround) or (handle = DOWN and gear != EXTENDED) then phase := OPEN_DOOR
  else if door = OPEN then door := CLOSING else if door = CLOSING then door := CLOSED else phase := STOP_GENERAL endif endif endif
 case STOP_GENERAL:
  if (handle = UP and gear != RETRACTED and not onGround) or (handle = DOWN and gear != EXTENDED) then phase := OPEN_DOOR else phase := IDLE endif
 endswitch
 default init s0:
 function door = CLOSED
 function gear = EXTENDED
 function phase = IDLE

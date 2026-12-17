asm Latin1
// città: comment saved in Latin-1, not UTF-8
import ../STDL/StandardLibrary
signature:
	enum domain State = { IDLE | BUSY }
	controlled st: State
	controlled n: Integer
definitions:
	main rule r_main =
		st := BUSY
default init s0:
	function st = IDLE

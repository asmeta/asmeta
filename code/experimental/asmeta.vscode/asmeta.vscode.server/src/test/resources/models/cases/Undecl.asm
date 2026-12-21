asm Undecl
import ../STDL/StandardLibrary
signature:
	enum domain State = { IDLE | BUSY }
	controlled st: State
	controlled n: Integer
definitions:
	main rule r_main =
		foo := BUSY

module BrokenLib
import ../../STDL/StandardLibrary
export *
signature:
	controlled m: Integer
definitions:
	rule r_set =
		m := 1
		endpar

// simple choose with a big domain, to have the if covered one must take another value
// with true guard and a branch inside
// RANDOM TEST GENERATION:
// with shuffle it will change $i and it may take CC
// without shuffle it will choose always AA and no branch

asm simplechooseBiGDomain
import StandardLibrary
	
signature:
    enum domain Letter = {AA, BB, CC, DD, EE, FF, GG, HH}
	controlled myLetter: Letter

definitions:
	main rule r_Main =
		choose $i in Letter do
				if $i = CC	then
					myLetter := $i
				else
					myLetter := AA
				endif

default init s0:

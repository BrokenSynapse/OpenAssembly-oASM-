(module
  (import "stitch_v1" "read" (func $read (result i32)))
  (import "stitch_v1" "edit" (func $edit (param i32)))
  (import "stitch_v1" "draw" (func $draw))
  (import "stitch_v1" "submit" (func $submit (result i32)))
  (import "stitch_v1" "cursor" (func $cursor (result i32)))
  (import "stitch_v1" "size" (func $size (result i32)))
  (import "stitch_v1" "move" (func $move (param i32)))
  (import "stitch_v1" "erase" (func $erase (param i32 i32)))
  ;; Indices are character boundaries in the adapter's line model.
  (func $key (export "key") (param $k i32)
    local.get $k i32.const 715 i32.eq if call $cursor i32.const 1 i32.sub call $move return end
    local.get $k i32.const 717 i32.eq if call $cursor i32.const 1 i32.add call $move return end
    local.get $k i32.const 711 i32.eq local.get $k i32.const 1 i32.eq i32.or if i32.const 0 call $move return end
    local.get $k i32.const 719 i32.eq local.get $k i32.const 5 i32.eq i32.or if call $size call $move return end
    local.get $k i32.const 8 i32.eq if call $cursor i32.const 1 i32.sub call $cursor call $erase return end
    local.get $k i32.const 723 i32.eq if call $cursor call $cursor i32.const 1 i32.add call $erase return end
    local.get $k i32.const 21 i32.eq if i32.const 0 call $cursor call $erase return end
    local.get $k i32.const 11 i32.eq if call $cursor call $size call $erase return end
    local.get $k call $edit)
  ;; submit returns 1 to continue editing. -1 is terminal EOF.
  (func (export "session")
    (local $input i32)
    (loop $again
      call $draw
      call $read local.set $input
      local.get $input i32.const -1 i32.eq if return end
      local.get $input i32.const 13 i32.eq
      if call $submit i32.eqz if return end
      else local.get $input call $key end
      br $again))
  ;; Pure lexer primitive. Values are independent of palette and display.
  (func (export "ascii") (param $c i32) (result i32)
    local.get $c i32.const 48 i32.ge_u local.get $c i32.const 57 i32.le_u i32.and
    if i32.const 2 return end
    local.get $c i32.const 65 i32.ge_u local.get $c i32.const 90 i32.le_u i32.and
    local.get $c i32.const 97 i32.ge_u local.get $c i32.const 122 i32.le_u i32.and i32.or
    local.get $c i32.const 95 i32.eq i32.or if i32.const 1 return end
    i32.const 0))

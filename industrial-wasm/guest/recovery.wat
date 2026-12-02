(module
  (import "industrial_v1" "barrier" (func $barrier (param i32 i32)))
  (import "industrial_v1" "cpu_count" (func $count (result i32)))
  (import "industrial_v1" "start_secondary" (func $start (result i32)))
  ;; Fixed RAM, no per-context mutable globals, tables or startup section.
  (memory 1 1)
  (func $safe_point)
  ;; A owns one slot and B owns the other throughout each epoch.
  (func (export "industrial_main") (local $n i32) (local $p i32) (local $workers i32)
    call $count i32.const 2 i32.eq
    if call $start local.set $workers end
    (loop $dispatch
      i32.const 128 local.get $n i32.const 1431655765 i32.xor i32.store
      i32.const 128 i32.load local.get $n i32.const 1431655765 i32.xor i32.ne
      if unreachable end
      local.get $n i32.const 1 i32.add local.tee $n
      i32.const 1 i32.and i32.const 4 i32.shl i32.const 64 i32.add local.set $p
      local.get $n i32.const 2 i32.gt_u
      if
        local.get $p i32.load offset=8 local.get $n i32.const 2 i32.sub i32.ne
        if unreachable end
        local.get $p i32.load offset=4 local.get $n i32.const 2 i32.sub i32.const 3 i32.mul i32.ne
        if unreachable end
      end
      ;; Job descriptor contains a pointer to its payload in guest RAM.
      local.get $p local.get $p i32.const 12 i32.add i32.store
      local.get $p local.get $n i32.store offset=12
      local.get $workers i32.eqz
      if
        local.get $p local.get $n i32.const 3 i32.mul i32.store offset=4
        local.get $p local.get $n i32.store offset=8
      end
      local.get $n local.get $n i32.const 3 i32.mul call $barrier
      br $dispatch))
  (func (export "industrial_secondary") (local $completed i32) (local $p i32)
    ;; Wait for A to publish the first descriptor.
    ;; The guest starts B after publishing work at the first barrier.
    (loop $work
      local.get $completed i32.const 1 i32.add local.tee $completed
      i32.const 1 i32.and i32.const 4 i32.shl i32.const 64 i32.add local.set $p
      local.get $p i32.load i32.load local.get $completed i32.ne
      if unreachable end
      local.get $p local.get $p i32.load i32.load i32.const 3 i32.mul i32.store offset=4
      local.get $p local.get $completed i32.store offset=8
      local.get $completed local.get $p i32.load offset=4 call $barrier
      br $work)))


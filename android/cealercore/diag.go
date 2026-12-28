package cealercore

import (
	"context"

	"github.com/xihale/snirect/internal/mobilebridge"
)

func (e *coreEngine) probeDNS(configJSON string) string {
	coreCfg, err := e.buildCoreConfig(configJSON)
	return mobilebridge.ProbeDNSJSON(context.Background(), coreCfg, err, "", nil)
}

func (e *coreEngine) testHost(host string, configJSON string) string {
	coreCfg, err := e.buildCoreConfig(configJSON)
	return mobilebridge.TestHostJSON(context.Background(), host, coreCfg, err, "", nil)
}
